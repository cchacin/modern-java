package org.acme.test;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.acme.analysis.AnomalyDetector;
import org.acme.analysis.HazardEngine;
import org.acme.model.FaultType;
import org.acme.model.Result;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.simulator.SensorDevice;
import org.acme.web.TelemetryIngestionHandler;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ResultTest implements WithAssertions {

    @Nested
    class ResultMonadOperations {

        @Test
        void shouldHandleSuccessOperationsCorrectly() {
            Result<String, Integer> result = Result.success("hello");

            assertThat(result.isSuccess()).isTrue();
            assertThat(result.isFailure()).isFalse();
            assertThat(result.orElse("fallback")).isEqualTo("hello");

            var successRun = new AtomicBoolean(false);
            result.onSuccess(v -> successRun.set(true));
            assertThat(successRun).isTrue();

            var failureRun = new AtomicBoolean(false);
            result.onFailure(e -> failureRun.set(true));
            assertThat(failureRun).isFalse();

            var mapped = result.map(String::toUpperCase);
            assertThat(mapped.orElse("")).isEqualTo("HELLO");

            var mappedErr = result.mapError(e -> e * 2);
            assertThat(mappedErr.isSuccess()).isTrue();
        }

        @Test
        void shouldHandleFailureOperationsCorrectly() {
            Result<String, Integer> result = Result.failure(404);

            assertThat(result.isSuccess()).isFalse();
            assertThat(result.isFailure()).isTrue();
            assertThat(result.orElse("default")).isEqualTo("default");

            var failureVal = new AtomicReference<Integer>();
            result.onFailure(failureVal::set);
            assertThat(failureVal.get()).isEqualTo(404);

            var mapped = result.map(String::toUpperCase);
            assertThat(mapped.isFailure()).isTrue();

            var mappedErr = result.mapError(e -> "Error " + e);
            assertThat(mappedErr.isFailure()).isTrue();
            mappedErr.onFailure(errStr -> assertThat(errStr).isEqualTo("Error 404"));
        }

        @Test
        void shouldEnforceNullChecksAndRecordMethods() {
            Result<String, String> succ = Result.success("ok");
            Result<String, String> fail = Result.failure("err");

            assertThatThrownBy(() -> succ.onSuccess(null)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> succ.onFailure(null)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> succ.map(null)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> succ.mapError(null)).isInstanceOf(NullPointerException.class);

            assertThat(succ.equals(Result.success("ok"))).isTrue();
            assertThat(succ.hashCode()).isEqualTo(Result.success("ok").hashCode());
            assertThat(succ.toString()).contains("Success");

            assertThat(fail.equals(Result.failure("err"))).isTrue();
            assertThat(fail.hashCode()).isEqualTo(Result.failure("err").hashCode());
            assertThat(fail.toString()).contains("Failure");
        }

        @Test
        void shouldTestSensorDeviceResultIntegration() {
            var device = new SensorDevice("dev-1", SensorType.TEMPERATURE, 1000, 20.0, 0.5, 0.0);
            device.injectFault(FaultType.CRASH);

            var res = device.generateReadingResult();
            assertThat(res.isFailure()).isTrue();

            device.injectFault(FaultType.CRASH);
            var reading = device.generateReading();
            assertThat(reading.value()).isEqualTo(-999.0);
        }

        @Test
        void shouldTestTelemetryIngestionResultParsingPermutations() {
            assertThat(TelemetryIngestionHandler.parseReadingResult("").isFailure()).isTrue();
            assertThat(TelemetryIngestionHandler.parseReadingResult("  ").isFailure()).isTrue();

            var invalidJsonVal =
                    TelemetryIngestionHandler.parseReadingResult(
                            "{\"sensorId\":\"s1\",\"type\":\"TEMPERATURE\",\"value\":\"abc\"}");
            assertThat(invalidJsonVal.isFailure()).isTrue();

            var invalidJsonType =
                    TelemetryIngestionHandler.parseReadingResult(
                            "{\"sensorId\":\"s1\",\"type\":\"INVALID\",\"value\":\"20\"}");
            assertThat(invalidJsonType.isFailure()).isTrue();

            var invalidFormVal =
                    TelemetryIngestionHandler.parseReadingResult(
                            "sensorId=s1&type=TEMPERATURE&value=abc");
            assertThat(invalidFormVal.isFailure()).isTrue();

            var invalidFormType =
                    TelemetryIngestionHandler.parseReadingResult(
                            "sensorId=s1&type=INVALID&value=20");
            assertThat(invalidFormType.isFailure()).isTrue();
        }

        @Test
        void shouldTestAnomalyAndHazardEngineResultMethods() {
            var nominalReading =
                    new SensorReading("s1", SensorType.TEMPERATURE, 22.0, Instant.now());
            var detectRes = AnomalyDetector.detectResult(nominalReading, 22.0);
            assertThat(detectRes.isSuccess()).isTrue();

            var hazardNull = HazardEngine.evaluateResult(null);
            assertThat(hazardNull.isFailure()).isTrue();

            var hazardNominal = HazardEngine.evaluateResult(List.of(nominalReading));
            assertThat(hazardNominal.isFailure()).isTrue();
        }
    }
}
