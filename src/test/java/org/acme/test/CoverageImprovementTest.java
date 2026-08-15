package org.acme.test;

import java.time.Instant;
import org.acme.analysis.AnomalyDetector;
import org.acme.model.Alert;
import org.acme.model.FaultType;
import org.acme.model.Result;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.simulator.SensorDevice;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class CoverageImprovementTest implements WithAssertions {

    @Nested
    class DomainModelsCoverage {

        @Test
        void testResultMethods() {
            var reading = new SensorReading("temp", SensorType.TEMPERATURE, 22.5, Instant.now());
            var alert = new Alert("temp", SensorType.TEMPERATURE, "Anomaly message", Instant.now());

            var success = Result.<SensorReading, Alert>success(reading);
            var failure = Result.<SensorReading, Alert>failure(alert);

            // Test deconstruction and records
            assertThat(success).isInstanceOf(Result.Success.class);
            assertThat(failure).isInstanceOf(Result.Failure.class);

            // Test success record details
            var sRec = (Result.Success<SensorReading, Alert>) success;
            assertThat(sRec.value()).isEqualTo(reading);
            assertThat(sRec.toString()).contains("Success");
            assertThat(sRec.hashCode()).isNotZero();
            assertThat(sRec.equals(sRec)).isTrue();
            assertThat(sRec.equals(null)).isFalse();
            assertThat(sRec.equals(new Result.Success<>(reading))).isTrue();

            // Test failure record details
            var fRec = (Result.Failure<SensorReading, Alert>) failure;
            assertThat(fRec.error()).isEqualTo(alert);
            assertThat(fRec.toString()).contains("Failure");
            assertThat(fRec.hashCode()).isNotZero();
            assertThat(fRec.equals(fRec)).isTrue();
            assertThat(fRec.equals(null)).isFalse();
            assertThat(fRec.equals(new Result.Failure<>(alert))).isTrue();
        }

        @Test
        void testSensorDeviceAnomalyBranches() {
            // Test all SensorTypes with 100% anomalyChance to cover anomaly switches
            for (var type : SensorType.values()) {
                var deviceAnomaly =
                        new SensorDevice("dev-anomaly-" + type, type, 1000, 20.0, 1.0, 1.0);
                var readingAnomaly = deviceAnomaly.generateReading();
                assertThat(readingAnomaly.sensorId()).isEqualTo("dev-anomaly-" + type);

                // Test with 0% anomalyChance to cover normal branches
                var deviceNormal =
                        new SensorDevice("dev-normal-" + type, type, 1000, 20.0, 1.0, 0.0);
                var readingNormal = deviceNormal.generateReading();
                assertThat(readingNormal.sensorId()).isEqualTo("dev-normal-" + type);
            }
        }

        @Test
        void testAnomalyDetectorDetailedBranches() {
            var now = Instant.now();

            // 1. Temperature High > 40.0
            var t1 =
                    AnomalyDetector.detect(
                            new SensorReading("t1", SensorType.TEMPERATURE, 42.0, now), 20.0);
            assertThat(t1).isPresent();
            assertThat(t1.get().message()).contains("Critical high temperature");

            // 2. Temperature Low < 5.0
            var t2 =
                    AnomalyDetector.detect(
                            new SensorReading("t1", SensorType.TEMPERATURE, 4.0, now), 20.0);
            assertThat(t2).isPresent();
            assertThat(t2.get().message()).contains("Critical low temperature");

            // 3. Temperature Sudden Shift
            var t3 =
                    AnomalyDetector.detect(
                            new SensorReading("t1", SensorType.TEMPERATURE, 26.0, now), 20.0);
            assertThat(t3).isPresent();
            assertThat(t3.get().message()).contains("Sudden temperature shift");

            // 4. Humidity Low < 15.0
            var h1 =
                    AnomalyDetector.detect(
                            new SensorReading("h1", SensorType.HUMIDITY, 10.0, now), 50.0);
            assertThat(h1).isPresent();
            assertThat(h1.get().message()).contains("Out-of-bound humidity");

            // 5. Humidity High > 85.0
            var h2 =
                    AnomalyDetector.detect(
                            new SensorReading("h1", SensorType.HUMIDITY, 90.0, now), 50.0);
            assertThat(h2).isPresent();
            assertThat(h2.get().message()).contains("Out-of-bound humidity");

            // 6. Air Quality > 100.0
            var a1 =
                    AnomalyDetector.detect(
                            new SensorReading("a1", SensorType.AIR_QUALITY, 105.0, now), 50.0);
            assertThat(a1).isPresent();
            assertThat(a1.get().message()).contains("Poor air quality");

            // 7. Power > 3000.0
            var p1 =
                    AnomalyDetector.detect(
                            new SensorReading("p1", SensorType.POWER_CONSUMPTION, 3500.0, now),
                            500.0);
            assertThat(p1).isPresent();
            assertThat(p1.get().message()).contains("Critical power surge");

            // 8. Power Sudden Spike
            var p2 =
                    AnomalyDetector.detect(
                            new SensorReading("p1", SensorType.POWER_CONSUMPTION, 1100.0, now),
                            500.0);
            assertThat(p2).isPresent();
            assertThat(p2.get().message()).contains("Sudden power consumption spike");

            // 9. Nominal cases (should be empty)
            assertThat(
                            AnomalyDetector.detect(
                                    new SensorReading("t1", SensorType.TEMPERATURE, 22.0, now),
                                    22.0))
                    .isEmpty();
            assertThat(
                            AnomalyDetector.detect(
                                    new SensorReading("h1", SensorType.HUMIDITY, 50.0, now), 50.0))
                    .isEmpty();
            assertThat(
                            AnomalyDetector.detect(
                                    new SensorReading("a1", SensorType.AIR_QUALITY, 50.0, now),
                                    50.0))
                    .isEmpty();
            assertThat(
                            AnomalyDetector.detect(
                                    new SensorReading(
                                            "p1", SensorType.POWER_CONSUMPTION, 500.0, now),
                                    500.0))
                    .isEmpty();
        }

        @Test
        void testFaultInjectionPermutations() {
            var device = new SensorDevice("temp-1", SensorType.TEMPERATURE, 1000, 20.0, 1.0, 0.0);
            assertThat(device.getType()).isEqualTo(SensorType.TEMPERATURE);

            device.injectFault(FaultType.TEMP_SPIKE);
            var spike = device.generateReading();
            assertThat(spike.value()).isEqualTo(45.0);

            device.injectFault(FaultType.POWER_SURGE);
            var surge = device.generateReading();
            assertThat(surge.value()).isEqualTo(3600.0);

            device.injectFault(FaultType.POOR_AQI);
            var aqi = device.generateReading();
            assertThat(aqi.value()).isEqualTo(150.0);

            device.injectFault(FaultType.CRASH);
            var crash = device.generateReading();
            assertThat(crash.value()).isEqualTo(-999.0);
        }
    }
}
