package org.acme.test;

import java.time.Instant;
import java.util.List;
import org.acme.analysis.*;
import org.acme.model.*;
import org.acme.simulator.*;
import org.acme.storage.*;
import org.acme.web.*;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class SvgHistoricalChartTest implements WithAssertions {

    @Nested
    class SvgChartGeneration {

        @Test
        void shouldHandleNullAndEmptyReadings() {
            var nullChart = SvgHistoricalChart.generate(null, "#6366f1");
            assertThat(nullChart).contains("No historical telemetry recorded");

            var emptyChart = SvgHistoricalChart.generate(List.of(), "#6366f1");
            assertThat(emptyChart).contains("No historical telemetry recorded");
        }

        @Test
        void shouldHandleSingleReading() {
            var reading = new SensorReading("temp-1", SensorType.TEMPERATURE, 25.0, Instant.now());
            var chart = SvgHistoricalChart.generate(List.of(reading), "#6366f1");

            assertThat(chart).contains("Single Reading Recorded: 25.0");
        }

        @Test
        void shouldGenerateFullSvgChartWithAnomalies() {
            var now = Instant.now();
            var readings =
                    List.of(
                            new SensorReading("temp-1", SensorType.TEMPERATURE, 22.0, now),
                            new SensorReading("temp-1", SensorType.TEMPERATURE, 23.0, now),
                            new SensorReading("temp-1", SensorType.TEMPERATURE, 45.0, now));

            var chart = SvgHistoricalChart.generate(readings, "#6366f1");

            assertThat(chart).contains("<svg viewBox=\"0 0 800 250\"");
            assertThat(chart).contains("fill=\"url(#hist-grad-");
            assertThat(chart).contains("stroke=\"#6366f1\"");
            assertThat(chart).contains("animate-pulse"); // Anomaly dot marker
            assertThat(chart).contains("Critical high temperature");
        }
    }
}
