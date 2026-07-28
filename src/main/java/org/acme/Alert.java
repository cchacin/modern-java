package org.acme;

import java.time.Instant;

public record Alert(String sensorId, SensorType type, String message, Instant timestamp) {
    public Alert {
        if (sensorId == null || sensorId.isBlank()) {
            throw new IllegalArgumentException("Sensor ID cannot be null or blank");
        }
        if (type == null) {
            throw new IllegalArgumentException("Sensor type cannot be null");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("Alert message cannot be null or blank");
        }
        if (timestamp == null) {
            throw new IllegalArgumentException("Timestamp cannot be null");
        }
    }
}
