package org.acme.analysis;

import java.lang.System.Logger.Level;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.StructuredTaskScope;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import org.acme.model.Alert;
import org.acme.model.HazardType;
import org.acme.model.Result;
import org.acme.model.SensorReading;
import org.acme.util.TraceLogger;

public final class TelemetryAnalyzer {

    private static final TraceLogger LOGGER = TraceLogger.getLogger(TelemetryAnalyzer.class);

    private static final int MAX_HISTORY_PER_SENSOR = 50;
    private static final int WINDOW_SIZE = 5;

    private final Map<String, Queue<Double>> sensorHistory = new ConcurrentHashMap<>();
    private final List<SensorReading> recentReadings = new CopyOnWriteArrayList<>();
    private final List<Alert> activeAlerts = new CopyOnWriteArrayList<>();
    private final List<Consumer<Result<SensorReading, Alert>>> listeners =
            new CopyOnWriteArrayList<>();

    private final Function<HazardType, Optional<Instant>> hazardLastEmittedReader;
    private final BiConsumer<HazardType, Instant> hazardLastEmittedWriter;
    private final Consumer<SensorReading> readingPersister;
    private final Consumer<Alert> alertPersister;
    private static final Duration HAZARD_COOLDOWN = Duration.ofSeconds(10);

    private final BiFunction<SensorReading, Double, Optional<Alert>> anomalyDetector;
    private final Function<double[], Double> predictor;

    public TelemetryAnalyzer() {
        this(AnomalyDetector::detect, VectorPredictor::predictNextValue);
    }

    public TelemetryAnalyzer(
            BiFunction<SensorReading, Double, Optional<Alert>> anomalyDetector,
            Function<double[], Double> predictor) {
        this(anomalyDetector, predictor, new ConcurrentHashMap<>());
    }

    public TelemetryAnalyzer(
            BiFunction<SensorReading, Double, Optional<Alert>> anomalyDetector,
            Function<double[], Double> predictor,
            Map<HazardType, Instant> hazardStorageMap) {
        this(
                anomalyDetector,
                predictor,
                type ->
                        Optional.ofNullable(
                                Objects.requireNonNull(
                                                hazardStorageMap, "hazardStorageMap cannot be null")
                                        .get(type)),
                hazardStorageMap::put);
    }

    public TelemetryAnalyzer(
            BiFunction<SensorReading, Double, Optional<Alert>> anomalyDetector,
            Function<double[], Double> predictor,
            Function<HazardType, Optional<Instant>> hazardLastEmittedReader,
            BiConsumer<HazardType, Instant> hazardLastEmittedWriter) {
        this(
                anomalyDetector,
                predictor,
                hazardLastEmittedReader,
                hazardLastEmittedWriter,
                r -> {},
                a -> {});
    }

    public TelemetryAnalyzer(
            BiFunction<SensorReading, Double, Optional<Alert>> anomalyDetector,
            Function<double[], Double> predictor,
            Function<HazardType, Optional<Instant>> hazardLastEmittedReader,
            BiConsumer<HazardType, Instant> hazardLastEmittedWriter,
            Consumer<SensorReading> readingPersister,
            Consumer<Alert> alertPersister) {
        this.anomalyDetector =
                Objects.requireNonNull(anomalyDetector, "anomalyDetector cannot be null");
        this.predictor = Objects.requireNonNull(predictor, "predictor cannot be null");
        this.hazardLastEmittedReader =
                Objects.requireNonNull(
                        hazardLastEmittedReader, "hazardLastEmittedReader cannot be null");
        this.hazardLastEmittedWriter =
                Objects.requireNonNull(
                        hazardLastEmittedWriter, "hazardLastEmittedWriter cannot be null");
        this.readingPersister =
                Objects.requireNonNull(readingPersister, "readingPersister cannot be null");
        this.alertPersister =
                Objects.requireNonNull(alertPersister, "alertPersister cannot be null");
    }

    /**
     * Ingests and analyzes a sensor reading. Calculates the moving average, checks for anomalies,
     * and records alerts if found.
     *
     * @param reading the sensor reading to process
     * @return a Success containing the reading, or a Failure containing the Alert if anomalous
     */
    public Result<SensorReading, Alert> analyze(SensorReading reading) {
        recentReadings.add(reading);
        // Clean up excess global history to prevent memory leak
        if (recentReadings.size() > 500) {
            recentReadings.removeFirst();
        }

        // Get or initialize sensor history
        var history = sensorHistory.computeIfAbsent(reading.sensorId(), k -> new ArrayDeque<>());

        double movingAvg;
        synchronized (history) {
            history.add(reading.value());
            if (history.size() > MAX_HISTORY_PER_SENSOR) {
                history.poll();
            }

            // Calculate moving average using Stream Gatherer
            movingAvg =
                    history.stream()
                            .gather(TelemetryGatherers.movingAverage(WINDOW_SIZE))
                            .reduce((first, second) -> second)
                            .orElse(reading.value());
        }

        // Run compound hazard detection across network first with deduplication cooldown
        var hazardOpt = HazardEngine.evaluate(recentReadings);
        Optional<Alert> alertOpt = Optional.empty();

        if (hazardOpt.isPresent()) {
            var hazard = hazardOpt.get();
            var lastEmittedOpt = hazardLastEmittedReader.apply(hazard.type());
            var now = hazard.timestamp();

            if (lastEmittedOpt.isEmpty()
                    || Duration.between(lastEmittedOpt.get(), now).compareTo(HAZARD_COOLDOWN) > 0) {
                hazardLastEmittedWriter.accept(hazard.type(), now);
                LOGGER.log(
                        Level.WARNING,
                        "COMPOUND HAZARD DETECTED: {0} ({1})",
                        hazard.description(),
                        hazard.type());
                alertOpt =
                        Optional.of(
                                new Alert(
                                        hazard.hazardId(),
                                        reading.type(),
                                        hazard.description(),
                                        hazard.timestamp()));
            }
        }

        if (alertOpt.isEmpty()) {
            // Fall back to single-sensor anomaly detection
            alertOpt = anomalyDetector.apply(reading, movingAvg);
            if (alertOpt.isPresent()) {
                LOGGER.log(
                        Level.WARNING,
                        "SENSOR ANOMALY DETECTED [{0}]: {1}",
                        reading.sensorId(),
                        alertOpt.get().message());
            }
        }

        Result<SensorReading, Alert> result;
        if (alertOpt.isPresent()) {
            var alert = alertOpt.get();
            activeAlerts.add(alert);
            if (activeAlerts.size() > 100) {
                activeAlerts.removeFirst();
            }
            result = Result.failure(alert);
        } else {
            result = Result.success(reading);
        }

        // Parallel non-blocking side-effect execution (Database Persistence & SSE Listeners) via
        // StructuredTaskScope
        try (var scope = StructuredTaskScope.open(StructuredTaskScope.Joiner.awaitAll())) {
            scope.fork(
                    () -> {
                        readingPersister.accept(reading);
                        if (result instanceof Result.Failure<SensorReading, Alert>(var alert)) {
                            alertPersister.accept(alert);
                        }
                        return null;
                    });

            scope.fork(
                    () -> {
                        listeners.forEach(
                                listener -> {
                                    try {
                                        listener.accept(result);
                                    } catch (Exception ignored) {
                                    }
                                });
                        return null;
                    });
            scope.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        return result;
    }

    public void addListener(Consumer<Result<SensorReading, Alert>> listener) {
        listeners.add(listener);
    }

    public Result<SensorReading, Alert> recordAlert(Alert alert) {
        Objects.requireNonNull(alert, "Alert cannot be null");
        activeAlerts.add(alert);
        if (activeAlerts.size() > 100) {
            activeAlerts.removeFirst();
        }
        var result = Result.<SensorReading, Alert>failure(alert);

        try (var scope = StructuredTaskScope.open(StructuredTaskScope.Joiner.awaitAll())) {
            scope.fork(
                    () -> {
                        alertPersister.accept(alert);
                        return null;
                    });

            scope.fork(
                    () -> {
                        listeners.forEach(
                                listener -> {
                                    try {
                                        listener.accept(result);
                                    } catch (Exception ignored) {
                                    }
                                });
                        return null;
                    });
            scope.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        return result;
    }

    public List<SensorReading> getRecentReadings() {
        return List.copyOf(recentReadings);
    }

    public List<SensorReading> getRecentReadingsForSensor(String sensorId, int limit) {
        if (sensorId == null || sensorId.isBlank()) {
            return List.of();
        }
        var filtered = recentReadings.stream().filter(r -> sensorId.equals(r.sensorId())).toList();
        if (filtered.size() <= limit) {
            return filtered;
        }
        return filtered.subList(filtered.size() - limit, filtered.size());
    }

    public List<Alert> getActiveAlerts() {
        return List.copyOf(activeAlerts);
    }

    public double getMovingAverage(String sensorId) {
        var history = sensorHistory.get(sensorId);
        if (history == null || history.isEmpty()) {
            return 0.0;
        }
        synchronized (history) {
            return history.stream()
                    .gather(TelemetryGatherers.movingAverage(WINDOW_SIZE))
                    .reduce((first, second) -> second)
                    .orElse(0.0);
        }
    }

    public double getPredictedNext(String sensorId) {
        var history = sensorHistory.get(sensorId);
        if (history == null || history.size() < 2) {
            return Double.NaN;
        }
        synchronized (history) {
            var arr = history.stream().mapToDouble(Double::doubleValue).toArray();
            return predictor.apply(arr);
        }
    }

    public double[] getRecentHistory(String sensorId, int points) {
        var history = sensorHistory.get(sensorId);
        if (history == null || history.isEmpty()) {
            return new double[0];
        }
        synchronized (history) {
            return history.stream()
                    .mapToDouble(Double::doubleValue)
                    .skip(Math.max(0, history.size() - points))
                    .toArray();
        }
    }

    public void clearAlerts() {
        activeAlerts.clear();
    }
}
