package org.acme.storage;

import java.time.Instant;
import java.util.Optional;
import org.acme.analysis.TelemetryAnalyzer;
import org.acme.model.HazardType;

/** Pure Java hazard state repository replacing legacy JDBC hazard repository. */
public final class HazardRepository {

    private final TelemetryRepository repository;

    public HazardRepository(String storagePath) {
        this.repository = new TelemetryRepository(storagePath);
    }

    public Optional<Instant> getLastEmitted(HazardType type) {
        return repository.getLastEmitted(type);
    }

    public void recordEmitted(HazardType type, Instant timestamp) {
        repository.recordEmitted(type, timestamp);
    }

    public static TelemetryAnalyzer createAnalyzer(String storagePath) {
        return TelemetryRepository.createAnalyzer(storagePath);
    }
}
