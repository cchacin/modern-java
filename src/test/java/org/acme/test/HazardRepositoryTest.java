package org.acme.test;

import java.time.Instant;
import org.acme.model.HazardType;
import org.acme.model.Result;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.storage.HazardRepository;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class HazardRepositoryTest implements WithAssertions {

    private String createUniqueStoragePath() {
        return "target/test-storage-" + System.nanoTime() + ".dat";
    }

    @Nested
    class PureJavaStoragePermutations {

        @Test
        void shouldInitializeSchemaAndPersistHazardStateInMemory() {
            var storagePath = createUniqueStoragePath();
            var repository = new HazardRepository(storagePath);

            assertThat(repository.getLastEmitted(HazardType.ELECTRICAL_FIRE_RISK)).isEmpty();

            var now = Instant.now();
            repository.recordEmitted(HazardType.ELECTRICAL_FIRE_RISK, now);

            var retrievedOpt = repository.getLastEmitted(HazardType.ELECTRICAL_FIRE_RISK);
            assertThat(retrievedOpt).isPresent();
            assertThat(retrievedOpt.get()).isEqualTo(now);
        }

        @Test
        void shouldUpsertHazardStateTimestampWhenReEmitted() {
            var storagePath = createUniqueStoragePath();
            var repository = new HazardRepository(storagePath);

            var t1 = Instant.now().minusSeconds(100);
            var t2 = Instant.now();

            repository.recordEmitted(HazardType.VENTILATION_EMERGENCY, t1);
            assertThat(repository.getLastEmitted(HazardType.VENTILATION_EMERGENCY)).contains(t1);

            repository.recordEmitted(HazardType.VENTILATION_EMERGENCY, t2);
            assertThat(repository.getLastEmitted(HazardType.VENTILATION_EMERGENCY)).contains(t2);
        }

        @Test
        void shouldHandleNullInputsGracefully() {
            var storagePath = createUniqueStoragePath();
            var repository = new HazardRepository(storagePath);

            assertThat(repository.getLastEmitted(null)).isEmpty();
            assertThatCode(() -> repository.recordEmitted(null, Instant.now()))
                    .doesNotThrowAnyException();
            assertThatCode(() -> repository.recordEmitted(HazardType.GRID_OVERLOAD, null))
                    .doesNotThrowAnyException();
        }

        @Test
        void shouldCreateTelemetryAnalyzerViaFactoryMethod() {
            var storagePath = createUniqueStoragePath();
            var analyzer = HazardRepository.createAnalyzer(storagePath);

            var now = Instant.now();
            analyzer.analyze(new SensorReading("t1", SensorType.TEMPERATURE, 39.0, now));
            analyzer.analyze(new SensorReading("p1", SensorType.POWER_CONSUMPTION, 2800.0, now));
            var result =
                    analyzer.analyze(new SensorReading("a1", SensorType.AIR_QUALITY, 80.0, now));

            assertThat(result).isInstanceOf(Result.Failure.class);
            assertThat(analyzer.getActiveAlerts()).hasSize(1);
        }
    }
}
