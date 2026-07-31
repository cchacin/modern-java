package org.acme.model;

import java.time.Instant;
import java.util.Objects;

public record CompoundHazard(
        String hazardId,
        HazardType type,
        AlertSeverity severity,
        String description,
        Instant timestamp) {
    public CompoundHazard {
        if (hazardId == null || hazardId.isBlank()) {
            throw new IllegalArgumentException("Hazard ID cannot be null or blank");
        }
        Objects.requireNonNull(type, "Hazard type cannot be null");
        Objects.requireNonNull(severity, "Severity cannot be null");
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Description cannot be null or blank");
        }
        Objects.requireNonNull(timestamp, "Timestamp cannot be null");
    }
}
