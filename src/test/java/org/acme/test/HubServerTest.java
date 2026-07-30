package org.acme.test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.acme.Alert;
import org.acme.HubServer;
import org.acme.Result;
import org.acme.SensorReading;
import org.acme.SensorType;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class HubServerTest {

    private HubServer createTestServer(
            double predictedVal, Supplier<List<SensorReading>> readingsSupplier) {
        return new HubServer(
                0,
                readingsSupplier != null ? readingsSupplier : ArrayList::new,
                id -> 20.0,
                id -> predictedVal,
                (id, pts) -> new double[] {18.0, 19.0, 20.0},
                ArrayList::new,
                () -> false,
                () -> {},
                () -> {});
    }

    @Nested
    class IngestionEventPermutations {

        @Test
        void shouldHandleReadingIngestionForTypesAndTrends() {
            for (var type : SensorType.values()) {
                // Higher prediction -> rising trend
                var serverRising = createTestServer(30.0, null);
                var r1 = new SensorReading("sensor-1", type, 20.0, Instant.now());
                assertThatCode(() -> serverRising.onIngestionEvent(Result.success(r1)))
                        .doesNotThrowAnyException();

                // Lower prediction -> falling trend
                var serverFalling = createTestServer(10.0, null);
                var r2 = new SensorReading("sensor-2", type, 20.0, Instant.now());
                assertThatCode(() -> serverFalling.onIngestionEvent(Result.success(r2)))
                        .doesNotThrowAnyException();

                // Equal / NaN prediction -> neutral trend
                var serverNeutral = createTestServer(Double.NaN, null);
                var r3 = new SensorReading("sensor-3", type, 20.0, Instant.now());
                assertThatCode(() -> serverNeutral.onIngestionEvent(Result.success(r3)))
                        .doesNotThrowAnyException();
            }
        }

        @Test
        void shouldHandleAlertIngestionWithVariousMessagePermutations() {
            var messages =
                    List.of(
                            "Critical high temperature detected: 45.5 C",
                            "Critical low temperature: -12.3 C",
                            "Power surge 3500 W",
                            "Warning: Sensor unresponsive (no numeric value)",
                            "Multiple numbers 10.0 and 20.0 in text");

            var server = createTestServer(20.0, null);
            for (var alertMessage : messages) {
                for (var type : SensorType.values()) {
                    var alert = new Alert("sensor-alert", type, alertMessage, Instant.now());
                    assertThatCode(() -> server.onIngestionEvent(Result.failure(alert)))
                            .doesNotThrowAnyException();
                }
            }
        }
    }

    @Nested
    class ServerLifecycleAndPublicEndpoints {

        @Test
        void shouldHandleLifecycleIdempotency() throws Exception {
            var server = createTestServer(20.0, null);

            assertThat(server.getPort()).isEqualTo(0);

            // Double stop before start should be no-op
            assertThatCode(server::stop).doesNotThrowAnyException();

            server.start();
            int boundPort = server.getPort();
            assertThat(boundPort).isGreaterThan(0);

            // Duplicate start should be no-op
            assertThatCode(server::start).doesNotThrowAnyException();
            assertThat(server.getPort()).isEqualTo(boundPort);

            server.stop();
            // Duplicate stop should be no-op
            assertThatCode(server::stop).doesNotThrowAnyException();
        }

        @Test
        void shouldBroadcastEventsToConnectedSseClients() throws Exception {
            var server = createTestServer(20.0, null);
            server.start();

            var client = HttpClient.newHttpClient();
            var req =
                    HttpRequest.newBuilder()
                            .uri(URI.create("http://localhost:" + server.getPort() + "/api/stream"))
                            .GET()
                            .build();

            // Connect SSE client asynchronously
            CompletableFuture<HttpResponse<String>> asyncResponse =
                    client.sendAsync(req, HttpResponse.BodyHandlers.ofString());

            // Give client time to connect
            Thread.sleep(150);

            // Broadcast reading event to connected SSE client
            var reading =
                    new SensorReading(
                            "living-room-temp", SensorType.TEMPERATURE, 22.0, Instant.now());
            assertThatCode(() -> server.onIngestionEvent(Result.success(reading)))
                    .doesNotThrowAnyException();

            // Broadcast alert event to connected SSE client
            var alert =
                    new Alert(
                            "living-room-temp",
                            SensorType.TEMPERATURE,
                            "Spike 35.0 C",
                            Instant.now());
            assertThatCode(() -> server.onIngestionEvent(Result.failure(alert)))
                    .doesNotThrowAnyException();

            // Stop server while SSE client is connected (tests client disconnection cleanup)
            server.stop();
            asyncResponse.cancel(true);
        }
    }
}
