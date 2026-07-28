package org.acme.test;

import java.time.Instant;
import java.util.Optional;
import org.acme.Alert;
import org.acme.AnomalyDetector;
import org.acme.Result;
import org.acme.SensorReading;
import org.acme.SensorType;
import org.acme.TelemetryAnalyzer;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class TelemetryAnalyzerTest implements WithAssertions {

    @Nested
    class AnomalyDetection {

        @Test
        void shouldDetectCriticalHighTemperature() {
            SensorReading reading =
                    new SensorReading("temp-1", SensorType.TEMPERATURE, 42.5, Instant.now());
            Optional<Alert> alert = AnomalyDetector.detect(reading, 22.0);

            assertThat(alert).isPresent();
            assertThat(alert.get().sensorId()).isEqualTo("temp-1");
            assertThat(alert.get().message()).contains("Critical high temperature");
        }

        @Test
        void shouldDetectTemperatureSpikeAgainstRollingAverage() {
            SensorReading reading =
                    new SensorReading("temp-1", SensorType.TEMPERATURE, 30.0, Instant.now());
            Optional<Alert> alert = AnomalyDetector.detect(reading, 22.0);

            assertThat(alert).isPresent();
            assertThat(alert.get().message()).contains("Sudden temperature shift");
        }

        @Test
        void shouldDetectPoorAirQuality() {
            SensorReading reading =
                    new SensorReading("aqi-1", SensorType.AIR_QUALITY, 120.0, Instant.now());
            Optional<Alert> alert = AnomalyDetector.detect(reading, 50.0);

            assertThat(alert).isPresent();
            assertThat(alert.get().message()).contains("Poor air quality");
        }

        @Test
        void shouldNotDetectAnomalyForNormalReading() {
            SensorReading reading =
                    new SensorReading("temp-1", SensorType.TEMPERATURE, 22.0, Instant.now());
            Optional<Alert> alert = AnomalyDetector.detect(reading, 21.5);

            assertThat(alert).isEmpty();
        }
    }

    @Nested
    class AnalysisEngine {

        @Test
        void shouldIngestAndReturnSuccessForNormalReading() {
            TelemetryAnalyzer analyzer = new TelemetryAnalyzer();
            SensorReading reading =
                    new SensorReading("temp-1", SensorType.TEMPERATURE, 22.0, Instant.now());

            Result<SensorReading, Alert> result = analyzer.analyze(reading);

            assertThat(result).isInstanceOf(Result.Success.class);
            assertThat(analyzer.getRecentReadings()).contains(reading);
            assertThat(analyzer.getActiveAlerts()).isEmpty();
        }

        @Test
        void shouldIngestAndReturnFailureForAnomalousReading() {
            TelemetryAnalyzer analyzer = new TelemetryAnalyzer();
            SensorReading reading =
                    new SensorReading("temp-1", SensorType.TEMPERATURE, 45.0, Instant.now());

            Result<SensorReading, Alert> result = analyzer.analyze(reading);

            assertThat(result).isInstanceOf(Result.Failure.class);
            assertThat(analyzer.getRecentReadings()).contains(reading);
            assertThat(analyzer.getActiveAlerts()).hasSize(1);
        }

        @Test
        void shouldCalculateRollingAverageCorrectly() {
            TelemetryAnalyzer analyzer = new TelemetryAnalyzer();
            Instant now = Instant.now();

            analyzer.analyze(new SensorReading("temp-1", SensorType.TEMPERATURE, 10.0, now));
            analyzer.analyze(new SensorReading("temp-1", SensorType.TEMPERATURE, 20.0, now));
            analyzer.analyze(new SensorReading("temp-1", SensorType.TEMPERATURE, 30.0, now));

            // The moving average of window 5 over [10, 20, 30] is 20.0
            assertThat(analyzer.getMovingAverage("temp-1")).isEqualTo(20.0);
        }
    }
}
