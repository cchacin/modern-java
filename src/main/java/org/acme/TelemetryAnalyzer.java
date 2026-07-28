package org.acme;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

public final class TelemetryAnalyzer {

    private static final int MAX_HISTORY_PER_SENSOR = 50;
    private static final int WINDOW_SIZE = 5;

    private final Map<String, List<Double>> sensorHistory = new ConcurrentHashMap<>();
    private final List<SensorReading> recentReadings = new CopyOnWriteArrayList<>();
    private final List<Alert> activeAlerts = new CopyOnWriteArrayList<>();
    private final List<Consumer<Result<SensorReading, Alert>>> listeners =
            new CopyOnWriteArrayList<>();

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
            recentReadings.remove(0);
        }

        // Get or initialize sensor history
        List<Double> history =
                sensorHistory.computeIfAbsent(
                        reading.sensorId(), k -> Collections.synchronizedList(new ArrayList<>()));

        double movingAvg;
        synchronized (history) {
            history.add(reading.value());
            if (history.size() > MAX_HISTORY_PER_SENSOR) {
                history.remove(0);
            }

            // Calculate moving average using Stream Gatherer
            movingAvg =
                    history.stream()
                            .gather(TelemetryGatherers.movingAverage(WINDOW_SIZE))
                            .reduce((first, second) -> second)
                            .orElse(reading.value());
        }

        // Run anomaly detection
        var alertOpt = AnomalyDetector.detect(reading, movingAvg);

        Result<SensorReading, Alert> result;
        if (alertOpt.isPresent()) {
            Alert alert = alertOpt.get();
            activeAlerts.add(alert);
            if (activeAlerts.size() > 100) {
                activeAlerts.remove(0);
            }
            result = Result.failure(alert);
        } else {
            result = Result.success(reading);
        }

        // Notify listeners
        listeners.forEach(
                listener -> {
                    try {
                        listener.accept(result);
                    } catch (Exception e) {
                        // Ignore listener errors
                    }
                });

        return result;
    }

    public void addListener(Consumer<Result<SensorReading, Alert>> listener) {
        listeners.add(listener);
    }

    public void removeListener(Consumer<Result<SensorReading, Alert>> listener) {
        listeners.remove(listener);
    }

    public List<SensorReading> getRecentReadings() {
        return List.copyOf(recentReadings);
    }

    public List<Alert> getActiveAlerts() {
        return List.copyOf(activeAlerts);
    }

    public double getMovingAverage(String sensorId) {
        List<Double> history = sensorHistory.get(sensorId);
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

    public void clear() {
        sensorHistory.clear();
        recentReadings.clear();
        activeAlerts.clear();
    }
}
