package org.acme.test;

import java.time.Instant;
import org.acme.HazardType;
import org.acme.JdbcHazardRepository;
import org.acme.Result;
import org.acme.SensorReading;
import org.acme.SensorType;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class JdbcHazardRepositoryTest implements WithAssertions {

    private String createUniqueDbUrl() {
        return "jdbc:sqlite:target/test-db-" + System.nanoTime() + ".db";
    }

    @Nested
    class SqliteStoragePermutations {

        @Test
        void shouldInitializeSchemaAndPersistHazardStateInMemory() {
            var jdbcUrl = createUniqueDbUrl();
            var repository = new JdbcHazardRepository(jdbcUrl);

            assertThat(repository.getLastEmitted(HazardType.ELECTRICAL_FIRE_RISK)).isEmpty();

            var now = Instant.now();
            repository.recordEmitted(HazardType.ELECTRICAL_FIRE_RISK, now);

            var retrievedOpt = repository.getLastEmitted(HazardType.ELECTRICAL_FIRE_RISK);
            assertThat(retrievedOpt).isPresent();
            assertThat(retrievedOpt.get()).isEqualTo(now);
        }

        @Test
        void shouldUpsertHazardStateTimestampWhenReEmitted() {
            var jdbcUrl = createUniqueDbUrl();
            var repository = new JdbcHazardRepository(jdbcUrl);

            var t1 = Instant.now().minusSeconds(100);
            var t2 = Instant.now();

            repository.recordEmitted(HazardType.VENTILATION_EMERGENCY, t1);
            assertThat(repository.getLastEmitted(HazardType.VENTILATION_EMERGENCY)).contains(t1);

            repository.recordEmitted(HazardType.VENTILATION_EMERGENCY, t2);
            assertThat(repository.getLastEmitted(HazardType.VENTILATION_EMERGENCY)).contains(t2);
        }

        @Test
        void shouldHandleNullInputsGracefully() {
            var jdbcUrl = createUniqueDbUrl();
            var repository = new JdbcHazardRepository(jdbcUrl);

            assertThat(repository.getLastEmitted(null)).isEmpty();
            assertThatCode(() -> repository.recordEmitted(null, Instant.now()))
                    .doesNotThrowAnyException();
            assertThatCode(() -> repository.recordEmitted(HazardType.GRID_OVERLOAD, null))
                    .doesNotThrowAnyException();
        }

        @Test
        void shouldCreateTelemetryAnalyzerViaFactoryMethod() {
            var jdbcUrl = createUniqueDbUrl();
            var analyzer = JdbcHazardRepository.createAnalyzer(jdbcUrl);

            var now = Instant.now();
            analyzer.analyze(new SensorReading("t1", SensorType.TEMPERATURE, 39.0, now));
            analyzer.analyze(new SensorReading("p1", SensorType.POWER_CONSUMPTION, 2800.0, now));
            var result =
                    analyzer.analyze(new SensorReading("a1", SensorType.AIR_QUALITY, 80.0, now));

            assertThat(result).isInstanceOf(Result.Failure.class);
            assertThat(analyzer.getActiveAlerts()).hasSize(1);
        }

        @Test
        void shouldHandleInvalidJdbcUrlGracefully() {
            var invalidUrl = "jdbc:invalid_db_protocol://foo";
            var repository = new JdbcHazardRepository(invalidUrl);

            assertThat(repository.getLastEmitted(HazardType.ELECTRICAL_FIRE_RISK)).isEmpty();
            assertThatCode(
                            () ->
                                    repository.recordEmitted(
                                            HazardType.ELECTRICAL_FIRE_RISK, Instant.now()))
                    .doesNotThrowAnyException();
        }
    }
}
