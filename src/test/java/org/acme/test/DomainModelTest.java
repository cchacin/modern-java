package org.acme.test;

import java.time.Instant;
import org.acme.model.Alert;
import org.acme.model.AlertSeverity;
import org.acme.model.CompoundHazard;
import org.acme.model.HazardType;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.util.TraceContext;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class DomainModelTest implements WithAssertions {

    @Nested
    class RecordCoverageTests {

        @Test
        void shouldTestSensorReadingRecordMethods() {
            var now = Instant.now();
            var r1 = new SensorReading("s1", SensorType.TEMPERATURE, 22.5, now);
            var r2 = new SensorReading("s1", SensorType.TEMPERATURE, 22.5, now);
            var r3 = new SensorReading("s2", SensorType.HUMIDITY, 50.0, now);

            assertThat(r1).isEqualTo(r2);
            assertThat(r1).isNotEqualTo(r3);
            assertThat(r1.hashCode()).isEqualTo(r2.hashCode());
            assertThat(r1.toString()).contains("s1").contains("TEMPERATURE");
        }

        @Test
        void shouldTestAlertRecordMethods() {
            var now = Instant.now();
            var a1 = new Alert("s1", SensorType.TEMPERATURE, "Spike", now);
            var a2 = new Alert("s1", SensorType.TEMPERATURE, "Spike", now);
            var a3 = new Alert("s2", SensorType.HUMIDITY, "Drop", now);

            assertThat(a1).isEqualTo(a2);
            assertThat(a1).isNotEqualTo(a3);
            assertThat(a1.hashCode()).isEqualTo(a2.hashCode());
            assertThat(a1.toString()).contains("s1").contains("Spike");
        }

        @Test
        void shouldTestCompoundHazardRecordMethods() {
            var now = Instant.now();
            var h1 =
                    new CompoundHazard(
                            "h1",
                            HazardType.ELECTRICAL_FIRE_RISK,
                            AlertSeverity.EMERGENCY,
                            "Fire!",
                            now);
            var h2 =
                    new CompoundHazard(
                            "h1",
                            HazardType.ELECTRICAL_FIRE_RISK,
                            AlertSeverity.EMERGENCY,
                            "Fire!",
                            now);
            var h3 =
                    new CompoundHazard(
                            "h2",
                            HazardType.GRID_OVERLOAD,
                            AlertSeverity.CRITICAL,
                            "Overload!",
                            now);

            assertThat(h1).isEqualTo(h2);
            assertThat(h1).isNotEqualTo(h3);
            assertThat(h1.hashCode()).isEqualTo(h2.hashCode());
            assertThat(h1.toString()).contains("h1").contains("ELECTRICAL_FIRE_RISK");
        }

        @Test
        void shouldTestTraceContextBoundFormatting() {
            TraceContext.runWithTrace(
                    "req-bound-1",
                    () -> {
                        assertThat(TraceContext.formatLogMessage("Processing"))
                                .contains("[traceId=req-bound-1] Processing");
                    });
        }
    }
}
