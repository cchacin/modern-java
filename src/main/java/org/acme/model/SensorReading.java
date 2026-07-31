package org.acme.model;

import java.time.Instant;
import java.util.Objects;

public record SensorReading(String sensorId, SensorType type, double value, Instant timestamp) {
    public SensorReading {
        if (sensorId == null || sensorId.isBlank()) {
            throw new IllegalArgumentException("Sensor ID cannot be null or blank");
        }
        Objects.requireNonNull(type, "Sensor type cannot be null");
        Objects.requireNonNull(timestamp, "Timestamp cannot be null");
    }
}
