package org.acme.test;

import java.time.Instant;
import org.acme.Alert;
import org.acme.HazardType;
import org.acme.JdbcTelemetryRepository;
import org.acme.Result;
import org.acme.SensorReading;
import org.acme.SensorType;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class JdbcTelemetryRepositoryTest implements WithAssertions {

    private String createUniqueDbUrl() {
        return "jdbc:sqlite:target/test-db-telemetry-" + System.nanoTime() + ".db";
    }

    @Nested
    class SqliteTelemetryStoragePermutations {

        @Test
        void shouldPersistAndRetrieveSensorReadings() {
            var jdbcUrl = createUniqueDbUrl();
            var repository = new JdbcTelemetryRepository(jdbcUrl);

            var reading1 = new SensorReading("temp-1", SensorType.TEMPERATURE, 22.5, Instant.now());
            var reading2 =
                    new SensorReading(
                            "power-1", SensorType.POWER_CONSUMPTION, 1500.0, Instant.now());

            repository.saveReading(reading1);
            repository.saveReading(reading2);

            var recentReadings = repository.getRecentReadingsFromDb(10);
            assertThat(recentReadings).hasSize(2);
            assertThat(recentReadings.get(0).sensorId()).isEqualTo("power-1");
            assertThat(recentReadings.get(1).sensorId()).isEqualTo("temp-1");

            var tempReadings = repository.getRecentReadingsForSensorFromDb("temp-1", 10);
            assertThat(tempReadings).hasSize(1);
            assertThat(tempReadings.get(0).sensorId()).isEqualTo("temp-1");

            assertThat(repository.getRecentReadingsForSensorFromDb(null, 5)).isEmpty();
            assertThat(repository.getRecentReadingsForSensorFromDb("", 5)).isEmpty();
        }

        @Test
        void shouldPersistAndRetrieveAlerts() {
            var jdbcUrl = createUniqueDbUrl();
            var repository = new JdbcTelemetryRepository(jdbcUrl);

            var alert =
                    new Alert(
                            "temp-1",
                            SensorType.TEMPERATURE,
                            "Critical temperature spike!",
                            Instant.now());
            repository.saveAlert(alert);

            var recentAlerts = repository.getRecentAlertsFromDb(10);
            assertThat(recentAlerts).hasSize(1);
            assertThat(recentAlerts.get(0).sensorId()).isEqualTo("temp-1");
            assertThat(recentAlerts.get(0).message()).contains("Critical temperature spike!");
        }

        @Test
        void shouldPersistHazardStatesAndSupportFactoryAnalyzer() {
            var jdbcUrl = createUniqueDbUrl();
            var analyzer = JdbcTelemetryRepository.createAnalyzer(jdbcUrl);

            var now = Instant.now();
            analyzer.analyze(new SensorReading("t1", SensorType.TEMPERATURE, 39.0, now));
            analyzer.analyze(new SensorReading("p1", SensorType.POWER_CONSUMPTION, 2800.0, now));
            var result =
                    analyzer.analyze(new SensorReading("a1", SensorType.AIR_QUALITY, 80.0, now));

            assertThat(result).isInstanceOf(Result.Failure.class);
            assertThat(analyzer.getActiveAlerts()).hasSize(1);

            var repository = new JdbcTelemetryRepository(jdbcUrl);
            var readingsFromDb = repository.getRecentReadingsFromDb(10);
            assertThat(readingsFromDb).hasSize(3);

            var alertsFromDb = repository.getRecentAlertsFromDb(10);
            assertThat(alertsFromDb).hasSize(1);
        }

        @Test
        void shouldHandleNullInputsAndErrorsGracefully() {
            var repository = new JdbcTelemetryRepository(createUniqueDbUrl());

            assertThatCode(() -> repository.saveReading(null)).doesNotThrowAnyException();
            assertThatCode(() -> repository.saveAlert(null)).doesNotThrowAnyException();
            assertThatCode(() -> repository.recordEmitted(null, null)).doesNotThrowAnyException();

            var invalidRepo = new JdbcTelemetryRepository("jdbc:invalid_db_protocol://foo");
            assertThat(invalidRepo.getRecentReadingsFromDb(5)).isEmpty();
            assertThat(invalidRepo.getRecentAlertsFromDb(5)).isEmpty();
            assertThat(invalidRepo.getLastEmitted(HazardType.ELECTRICAL_FIRE_RISK)).isEmpty();

            var dummyReading = new SensorReading("s1", SensorType.TEMPERATURE, 10.0, Instant.now());
            var dummyAlert = new Alert("s1", SensorType.TEMPERATURE, "test error", Instant.now());
            assertThatCode(() -> invalidRepo.saveReading(dummyReading)).doesNotThrowAnyException();
            assertThatCode(() -> invalidRepo.saveAlert(dummyAlert)).doesNotThrowAnyException();
            assertThatCode(
                            () ->
                                    invalidRepo.recordEmitted(
                                            HazardType.ELECTRICAL_FIRE_RISK, Instant.now()))
                    .doesNotThrowAnyException();
        }

        @Test
        void shouldFallbackToInMemoryAnalyzerWhenJdbcUrlIsMemoryOrNullOrInvalid() {
            var analyzerNull = JdbcTelemetryRepository.createAnalyzer(null);
            var analyzerMem = JdbcTelemetryRepository.createAnalyzer("memory");
            var analyzerNone = JdbcTelemetryRepository.createAnalyzer("none");
            var analyzerInvalid =
                    JdbcTelemetryRepository.createAnalyzer("jdbc:invalid_db_protocol://foo");

            assertThat(analyzerNull).isNotNull();
            assertThat(analyzerMem).isNotNull();
            assertThat(analyzerNone).isNotNull();
            assertThat(analyzerInvalid).isNotNull();
        }
    }
}
