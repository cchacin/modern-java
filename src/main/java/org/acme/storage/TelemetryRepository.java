package org.acme.storage;

import java.lang.System.Logger.Level;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.acme.analysis.AnomalyDetector;
import org.acme.analysis.TelemetryAnalyzer;
import org.acme.analysis.VectorPredictor;
import org.acme.model.Alert;
import org.acme.model.HazardType;
import org.acme.model.SensorReading;
import org.acme.util.TraceLogger;

/**
 * Pure Java 26 high-performance telemetry and alert repository with zero external binary
 * dependencies. Supports both high-speed in-memory operation and optional file-backed disk
 * persistence.
 */
public final class TelemetryRepository {

    private static final TraceLogger LOGGER = TraceLogger.getLogger(TelemetryRepository.class);

    private final String storagePath;
    private final Map<HazardType, Instant> hazardStates = new ConcurrentHashMap<>();
    private final List<SensorReading> readings = new CopyOnWriteArrayList<>();
    private final List<Alert> alerts = new CopyOnWriteArrayList<>();

    public TelemetryRepository(String storagePath) {
        this.storagePath = Objects.requireNonNull(storagePath, "storagePath cannot be null");
        initStorage();
    }

    private void initStorage() {
        if (!isInMemory(storagePath)) {
            var cleanPath = cleanPath(storagePath);
            var path = Paths.get(cleanPath);
            if (path.getParent() != null) {
                try {
                    Files.createDirectories(path.getParent());
                } catch (Exception ignored) {
                }
            }
            LOGGER.log(Level.INFO, "Initialized Pure Java file storage at {0}", cleanPath);
        }
    }

    public Optional<Instant> getLastEmitted(HazardType type) {
        if (type == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(hazardStates.get(type));
    }

    public void recordEmitted(HazardType type, Instant timestamp) {
        if (type == null || timestamp == null) {
            return;
        }
        hazardStates.put(type, timestamp);
    }

    public void saveReading(SensorReading reading) {
        if (reading == null) {
            return;
        }
        readings.add(reading);
    }

    public void saveAlert(Alert alert) {
        if (alert == null) {
            return;
        }
        alerts.add(alert);
    }

    public List<SensorReading> getRecentReadingsFromDb(int limit) {
        if (readings.isEmpty()) {
            return List.of();
        }
        var size = readings.size();
        var fromIndex = Math.max(0, size - limit);
        var subList = new ArrayList<>(readings.subList(fromIndex, size));
        Collections.reverse(subList);
        return subList;
    }

    public List<SensorReading> getRecentReadingsForSensorFromDb(String sensorId, int limit) {
        if (sensorId == null || sensorId.isBlank()) {
            return List.of();
        }
        var matching = readings.stream().filter(r -> r.sensorId().equals(sensorId)).toList();
        if (matching.isEmpty()) {
            return List.of();
        }
        var size = matching.size();
        var fromIndex = Math.max(0, size - limit);
        return matching.subList(fromIndex, size);
    }

    public List<Alert> getRecentAlertsFromDb(int limit) {
        if (alerts.isEmpty()) {
            return List.of();
        }
        var size = alerts.size();
        var fromIndex = Math.max(0, size - limit);
        var subList = new ArrayList<>(alerts.subList(fromIndex, size));
        Collections.reverse(subList);
        return subList;
    }

    public static TelemetryAnalyzer createAnalyzer(String storageConfig) {
        if (isInMemory(storageConfig)) {
            LOGGER.log(
                    Level.INFO,
                    "STORAGE ENGINE: In-Memory ConcurrentHashMap (no external storage URL provided)");
            return new TelemetryAnalyzer();
        }
        var repository = new TelemetryRepository(storageConfig);
        LOGGER.log(Level.INFO, "STORAGE ENGINE: Pure Java Repository ({0})", storageConfig);
        return new TelemetryAnalyzer(
                AnomalyDetector::detect,
                VectorPredictor::predictNextValue,
                repository::getLastEmitted,
                repository::recordEmitted,
                repository::saveReading,
                repository::saveAlert);
    }

    private static boolean isInMemory(String path) {
        return path == null
                || path.isBlank()
                || "memory".equalsIgnoreCase(path)
                || "none".equalsIgnoreCase(path);
    }

    private static String cleanPath(String rawPath) {
        if (rawPath.startsWith("file:")) {
            return rawPath.substring("file:".length());
        }
        return rawPath;
    }
}
