package org.acme.test;

import java.time.Instant;
import org.acme.analysis.*;
import org.acme.model.*;
import org.acme.storage.*;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TelemetryRepositoryTest implements WithAssertions {

    private String createUniqueStoragePath() {
        return "target/test-storage-telemetry-" + System.nanoTime() + ".dat";
    }

    @Nested
    class PureJavaTelemetryStoragePermutations {

        @Test
        void shouldPersistAndRetrieveSensorReadings() {
            var storagePath = createUniqueStoragePath();
            var repository = new TelemetryRepository(storagePath);

            var reading1 = new SensorReading("temp-1", SensorType.TEMPERATURE, 22.5, Instant.now());
            var reading2 =
                    new SensorReading(
                            "power-1", SensorType.POWER_CONSUMPTION, 1500.0, Instant.now());
            var reading3 = new SensorReading("temp-1", SensorType.TEMPERATURE, 25.0, Instant.now());

            repository.saveReading(reading1);
            repository.saveReading(reading2);
            repository.saveReading(reading3);

            var recentReadings = repository.getRecentReadingsFromDb(10);
            assertThat(recentReadings).hasSize(3);

            var limitedReadings = repository.getRecentReadingsFromDb(1);
            assertThat(limitedReadings).hasSize(1);
            assertThat(limitedReadings.get(0).sensorId()).isEqualTo("temp-1");

            var tempReadings = repository.getRecentReadingsForSensorFromDb("temp-1", 10);
            assertThat(tempReadings).hasSize(2);

            var tempReadingsLimited = repository.getRecentReadingsForSensorFromDb("temp-1", 1);
            assertThat(tempReadingsLimited).hasSize(1);

            assertThat(repository.getRecentReadingsForSensorFromDb(null, 5)).isEmpty();
            assertThat(repository.getRecentReadingsForSensorFromDb("", 5)).isEmpty();
            assertThat(repository.getRecentReadingsForSensorFromDb("non-existent", 5)).isEmpty();
        }

        @Test
        void shouldPersistAndRetrieveAlerts() {
            var storagePath = createUniqueStoragePath();
            var repository = new TelemetryRepository(storagePath);

            var alert1 =
                    new Alert(
                            "temp-1",
                            SensorType.TEMPERATURE,
                            "Critical temperature spike!",
                            Instant.now());
            var alert2 =
                    new Alert(
                            "power-1", SensorType.POWER_CONSUMPTION, "Power surge!", Instant.now());
            repository.saveAlert(alert1);
            repository.saveAlert(alert2);

            var recentAlerts = repository.getRecentAlertsFromDb(10);
            assertThat(recentAlerts).hasSize(2);

            var limitedAlerts = repository.getRecentAlertsFromDb(1);
            assertThat(limitedAlerts).hasSize(1);
            assertThat(limitedAlerts.get(0).sensorId()).isEqualTo("power-1");
        }

        @Test
        void shouldPersistHazardStatesAndSupportFactoryAnalyzer() {
            var storagePath = createUniqueStoragePath();
            var repository = new TelemetryRepository(storagePath);
            var now = Instant.now();

            repository.recordEmitted(HazardType.VENTILATION_EMERGENCY, now);
            assertThat(repository.getLastEmitted(HazardType.VENTILATION_EMERGENCY)).contains(now);

            var analyzer = TelemetryRepository.createAnalyzer(storagePath);
            analyzer.analyze(new SensorReading("t1", SensorType.TEMPERATURE, 39.0, now));
            analyzer.analyze(new SensorReading("p1", SensorType.POWER_CONSUMPTION, 2800.0, now));
            var result =
                    analyzer.analyze(new SensorReading("a1", SensorType.AIR_QUALITY, 80.0, now));

            assertThat(result).isInstanceOf(Result.Failure.class);
            assertThat(analyzer.getActiveAlerts()).hasSize(1);
        }

        @Test
        void shouldHandlePrefixesAndRootPathsInStorageConfig() {
            var repo1 = new TelemetryRepository("jdbc:sqlite:target/test-sqlite-prefix.dat");
            var repo2 = new TelemetryRepository("file:target/test-file-prefix.dat");
            var repo3 = new TelemetryRepository("standalone-test.dat");

            assertThat(repo1).isNotNull();
            assertThat(repo2).isNotNull();
            assertThat(repo3).isNotNull();
        }

        @Test
        void shouldHandleNullInputsAndErrorsGracefully() {
            var repository = new TelemetryRepository(createUniqueStoragePath());

            assertThatCode(() -> repository.saveReading(null)).doesNotThrowAnyException();
            assertThatCode(() -> repository.saveAlert(null)).doesNotThrowAnyException();
            assertThatCode(() -> repository.recordEmitted(null, null)).doesNotThrowAnyException();

            assertThat(repository.getRecentReadingsFromDb(5)).isEmpty();
            assertThat(repository.getRecentAlertsFromDb(5)).isEmpty();
            assertThat(repository.getLastEmitted(HazardType.ELECTRICAL_FIRE_RISK)).isEmpty();

            var dummyReading = new SensorReading("s1", SensorType.TEMPERATURE, 10.0, Instant.now());
            var dummyAlert = new Alert("s1", SensorType.TEMPERATURE, "test error", Instant.now());
            assertThatCode(() -> repository.saveReading(dummyReading)).doesNotThrowAnyException();
            assertThatCode(() -> repository.saveAlert(dummyAlert)).doesNotThrowAnyException();
            assertThatCode(
                            () ->
                                    repository.recordEmitted(
                                            HazardType.ELECTRICAL_FIRE_RISK, Instant.now()))
                    .doesNotThrowAnyException();
        }

        @Test
        void shouldFallbackToInMemoryAnalyzerWhenStorageConfigIsMemoryOrNullOrInvalid() {
            var analyzerNull = TelemetryRepository.createAnalyzer(null);
            var analyzerMem = TelemetryRepository.createAnalyzer("memory");
            var analyzerNone = TelemetryRepository.createAnalyzer("none");
            var analyzerFile = TelemetryRepository.createAnalyzer("target/test-storage.dat");

            assertThat(analyzerNull).isNotNull();
            assertThat(analyzerMem).isNotNull();
            assertThat(analyzerNone).isNotNull();
            assertThat(analyzerFile).isNotNull();
        }
    }
}
