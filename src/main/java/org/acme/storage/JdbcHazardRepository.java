package org.acme.storage;

import java.time.Instant;
import java.util.Optional;
import org.acme.analysis.*;
import org.acme.model.*;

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
