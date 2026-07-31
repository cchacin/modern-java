package org.acme.model;

import java.time.Instant;
import java.util.Objects;

public record Alert(String sensorId, SensorType type, String message, Instant timestamp) {
    public Alert {
        if (sensorId == null || sensorId.isBlank()) {
            throw new IllegalArgumentException("Sensor ID cannot be null or blank");
        }
        Objects.requireNonNull(type, "Sensor type cannot be null");
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Alert message cannot be null or blank");
        }
        Objects.requireNonNull(timestamp, "Timestamp cannot be null");
    }
}
