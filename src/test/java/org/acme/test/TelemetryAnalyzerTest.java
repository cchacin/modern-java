package org.acme.test;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.acme.analysis.AnomalyDetector;
import org.acme.analysis.TelemetryAnalyzer;
import org.acme.analysis.VectorPredictor;
import org.acme.model.Alert;
import org.acme.model.HazardType;
import org.acme.model.Result;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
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

        @Test
        void shouldAllowFunctionalInjectionForTesting() {
            var customDetectorCalled = new AtomicBoolean(false);
            var customPredictorCalled = new AtomicBoolean(false);

            TelemetryAnalyzer analyzer =
                    new TelemetryAnalyzer(
                            (reading, avg) -> {
                                customDetectorCalled.set(true);
                                return Optional.empty();
                            },
                            history -> {
                                customPredictorCalled.set(true);
                                return 99.9;
                            });

            SensorReading reading =
                    new SensorReading("temp-1", SensorType.TEMPERATURE, 22.0, Instant.now());
            analyzer.analyze(reading);

            // Trigger prediction
            analyzer.analyze(
                    new SensorReading("temp-1", SensorType.TEMPERATURE, 23.0, Instant.now()));
            var prediction = analyzer.getPredictedNext("temp-1");

            assertThat(customDetectorCalled.get()).isTrue();
            assertThat(customPredictorCalled.get()).isTrue();
            assertThat(prediction).isEqualTo(99.9);
        }

        @Test
        void shouldIgnoreListenerExceptions() {
            TelemetryAnalyzer analyzer = new TelemetryAnalyzer();
            analyzer.addListener(
                    result -> {
                        throw new RuntimeException("Simulated exception in listener");
                    });

            SensorReading reading =
                    new SensorReading("temp-1", SensorType.TEMPERATURE, 22.0, Instant.now());

            // Should complete successfully without throwing exceptions
            assertThatCode(() -> analyzer.analyze(reading)).doesNotThrowAnyException();
        }

        @Test
        void shouldDetectCompoundHazardInAnalyze() {
            var analyzer = new TelemetryAnalyzer();
            var now = Instant.now();

            analyzer.analyze(new SensorReading("temp-1", SensorType.TEMPERATURE, 39.0, now));
            analyzer.analyze(
                    new SensorReading("power-1", SensorType.POWER_CONSUMPTION, 2800.0, now));
            var result =
                    analyzer.analyze(new SensorReading("aqi-1", SensorType.AIR_QUALITY, 80.0, now));

            assertThat(result).isInstanceOf(Result.Failure.class);
            assertThat(analyzer.getActiveAlerts()).hasSize(1);
            assertThat(analyzer.getActiveAlerts().get(0).message())
                    .contains("CRITICAL: Combined high temp");
        }

        @Test
        void shouldSupportDecoupledHazardStorageConstructors() {
            var customStorageMap = new ConcurrentHashMap<HazardType, Instant>();
            var analyzerWithMap =
                    new TelemetryAnalyzer(
                            AnomalyDetector::detect,
                            VectorPredictor::predictNextValue,
                            customStorageMap);

            var now = Instant.now();
            analyzerWithMap.analyze(new SensorReading("t1", SensorType.TEMPERATURE, 39.0, now));
            analyzerWithMap.analyze(
                    new SensorReading("p1", SensorType.POWER_CONSUMPTION, 2800.0, now));
            analyzerWithMap.analyze(new SensorReading("a1", SensorType.AIR_QUALITY, 80.0, now));

            assertThat(customStorageMap).containsKey(HazardType.ELECTRICAL_FIRE_RISK);

            var readerCalled = new AtomicBoolean(false);
            var writerCalled = new AtomicBoolean(false);

            var analyzerFunctional =
                    new TelemetryAnalyzer(
                            AnomalyDetector::detect,
                            VectorPredictor::predictNextValue,
                            type -> {
                                readerCalled.set(true);
                                return Optional.empty();
                            },
                            (type, timestamp) -> writerCalled.set(true));

            analyzerFunctional.analyze(new SensorReading("t1", SensorType.TEMPERATURE, 39.0, now));
            analyzerFunctional.analyze(
                    new SensorReading("p1", SensorType.POWER_CONSUMPTION, 2800.0, now));
            analyzerFunctional.analyze(new SensorReading("a1", SensorType.AIR_QUALITY, 80.0, now));

            assertThat(readerCalled.get()).isTrue();
            assertThat(writerCalled.get()).isTrue();
        }

        @Test
        void shouldRecordAlertAndIgnoreListenerExceptions() {
            var analyzer = new TelemetryAnalyzer();
            analyzer.addListener(
                    result -> {
                        throw new RuntimeException("Listener error in recordAlert");
                    });

            var alert =
                    new Alert("sensor-1", SensorType.TEMPERATURE, "Manual alert", Instant.now());
            var result = analyzer.recordAlert(alert);

            assertThat(result).isInstanceOf(Result.Failure.class);
            assertThat(analyzer.getActiveAlerts()).contains(alert);
        }

        @Test
        void shouldFilterReadingsForSpecificSensor() {
            var analyzer = new TelemetryAnalyzer();
            var now = Instant.now();
            analyzer.analyze(new SensorReading("s1", SensorType.TEMPERATURE, 20.0, now));
            analyzer.analyze(new SensorReading("s2", SensorType.HUMIDITY, 50.0, now));
            analyzer.analyze(new SensorReading("s1", SensorType.TEMPERATURE, 21.0, now));

            var s1Readings = analyzer.getRecentReadingsForSensor("s1", 1);
            assertThat(s1Readings).hasSize(1);
            assertThat(s1Readings.get(0).value()).isEqualTo(21.0);

            var s1AllReadings = analyzer.getRecentReadingsForSensor("s1", 10);
            assertThat(s1AllReadings).hasSize(2);

            assertThat(analyzer.getRecentReadingsForSensor(null, 5)).isEmpty();
            assertThat(analyzer.getRecentReadingsForSensor("", 5)).isEmpty();
        }
    }
}
