package org.acme.test;

import java.time.Instant;
import java.util.List;
import org.acme.analysis.HazardEngine;
import org.acme.model.AlertSeverity;
import org.acme.model.CompoundHazard;
import org.acme.model.HazardType;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class HazardEngineTest implements WithAssertions {

    @Nested
    class CompoundHazardEvaluations {

        @Test
        void shouldDetectElectricalFireRisk() {
            var now = Instant.now();
            var readings =
                    List.of(
                            new SensorReading("t1", SensorType.TEMPERATURE, 42.0, now),
                            new SensorReading("p1", SensorType.POWER_CONSUMPTION, 2800.0, now),
                            new SensorReading("a1", SensorType.AIR_QUALITY, 85.0, now));

            var hazardOpt = HazardEngine.evaluate(readings);

            assertThat(hazardOpt).isPresent();
            var hazard = hazardOpt.get();
            assertThat(hazard.type()).isEqualTo(HazardType.ELECTRICAL_FIRE_RISK);
            assertThat(hazard.severity()).isEqualTo(AlertSeverity.EMERGENCY);
            assertThat(hazard.description()).contains("CRITICAL: Combined high temp");
        }

        @Test
        void shouldDetectVentilationEmergency() {
            var now = Instant.now();
            var readings =
                    List.of(
                            new SensorReading("h1", SensorType.HUMIDITY, 80.0, now),
                            new SensorReading("a1", SensorType.AIR_QUALITY, 100.0, now));

            var hazardOpt = HazardEngine.evaluate(readings);

            assertThat(hazardOpt).isPresent();
            var hazard = hazardOpt.get();
            assertThat(hazard.type()).isEqualTo(HazardType.VENTILATION_EMERGENCY);
            assertThat(hazard.severity()).isEqualTo(AlertSeverity.CRITICAL);
            assertThat(hazard.description()).contains("Ventilation required");
        }

        @Test
        void shouldDetectGridOverloadHazardWhenFireRiskNotTriggered() {
            var now = Instant.now();
            // maxAqi is 30.0 (< 70), so Electrical Fire Risk does not trigger, but Grid Overload
            // triggers
            var readings =
                    List.of(
                            new SensorReading("t1", SensorType.TEMPERATURE, 36.0, now),
                            new SensorReading("p1", SensorType.POWER_CONSUMPTION, 3400.0, now),
                            new SensorReading("a1", SensorType.AIR_QUALITY, 30.0, now));

            var hazardOpt = HazardEngine.evaluate(readings);

            assertThat(hazardOpt).isPresent();
            var hazard = hazardOpt.get();
            assertThat(hazard.type()).isEqualTo(HazardType.GRID_OVERLOAD);
            assertThat(hazard.severity()).isEqualTo(AlertSeverity.CRITICAL);
            assertThat(hazard.description()).contains("Main grid overload");
        }

        @Test
        void shouldReturnEmptyWhenNoHazardConditionsMet() {
            var now = Instant.now();
            var nominalReadings =
                    List.of(
                            new SensorReading("t1", SensorType.TEMPERATURE, 22.0, now),
                            new SensorReading("p1", SensorType.POWER_CONSUMPTION, 800.0, now),
                            new SensorReading("a1", SensorType.AIR_QUALITY, 20.0, now),
                            new SensorReading("h1", SensorType.HUMIDITY, 45.0, now));

            assertThat(HazardEngine.evaluate(nominalReadings)).isEmpty();
            assertThat(HazardEngine.evaluate(null)).isEmpty();
            assertThat(HazardEngine.evaluate(List.of())).isEmpty();
        }

        @Test
        void testEnumAndRecordCoverage() {
            var now = Instant.now();
            var hazard =
                    new CompoundHazard(
                            "h1",
                            HazardType.ELECTRICAL_FIRE_RISK,
                            AlertSeverity.EMERGENCY,
                            "Test hazard",
                            now);

            assertThat(hazard.hazardId()).isEqualTo("h1");
            assertThat(hazard.type().getDisplayName()).isEqualTo("Electrical Fire Risk");
            assertThat(hazard.severity()).isEqualTo(AlertSeverity.EMERGENCY);
            assertThat(hazard.description()).isEqualTo("Test hazard");
            assertThat(hazard.timestamp()).isEqualTo(now);

            for (var ht : HazardType.values()) {
                assertThat(HazardType.valueOf(ht.name())).isEqualTo(ht);
            }
            for (var s : AlertSeverity.values()) {
                assertThat(AlertSeverity.valueOf(s.name())).isEqualTo(s);
            }
        }
    }
}
