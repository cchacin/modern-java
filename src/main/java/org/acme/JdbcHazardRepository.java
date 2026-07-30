package org.acme;

import java.time.Instant;
import java.util.Optional;

public final class JdbcHazardRepository {

    private final JdbcTelemetryRepository repository;

    public JdbcHazardRepository(String jdbcUrl) {
        this.repository = new JdbcTelemetryRepository(jdbcUrl);
    }

    public Optional<Instant> getLastEmitted(HazardType type) {
        return repository.getLastEmitted(type);
    }

    public void recordEmitted(HazardType type, Instant timestamp) {
        repository.recordEmitted(type, timestamp);
    }

    public static TelemetryAnalyzer createAnalyzer(String jdbcUrl) {
        return JdbcTelemetryRepository.createAnalyzer(jdbcUrl);
    }
}
