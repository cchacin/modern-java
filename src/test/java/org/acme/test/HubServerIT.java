package org.acme.test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import org.acme.analysis.TelemetryAnalyzer;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.simulator.SensorNetworkSimulator;
import org.acme.web.HubServer;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class HubServerIT implements WithAssertions {

    private TelemetryAnalyzer analyzer;
    private SensorNetworkSimulator simulator;
    private HubServer server;
    private HttpClient client;

    @BeforeEach
    void setUp() throws IOException {
        analyzer = new TelemetryAnalyzer();
        simulator = new SensorNetworkSimulator(analyzer::analyze);
        // Bind to ephemeral port 0
        server =
                new HubServer(
                        0,
                        analyzer::getRecentReadings,
                        analyzer::getMovingAverage,
                        analyzer::getPredictedNext,
                        analyzer::getRecentHistory,
                        analyzer::getActiveAlerts,
                        simulator::isRunning,
                        simulator::start,
                        simulator::stop);
        analyzer.addListener(server::onIngestionEvent);
        server.start();
        client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_3).build();
    }

    @AfterEach
    void tearDown() {
        server.stop();
        simulator.stop();
    }

    @Nested
    class Endpoints {

        @Test
        void shouldServeDashboardHtmlAtRoot() throws Exception {
            // Populate simulator data and alert to cover active state rendering in
            // StaticFileHandler
            simulator.start();
            analyzer.analyze(
                    new SensorReading(
                            "living-room-temp", SensorType.TEMPERATURE, 45.0, Instant.now()));
            Thread.sleep(1200); // Allow simulator background tasks to run

            var uri = URI.create("http://localhost:" + server.getPort() + "/");
            var request = HttpRequest.newBuilder().uri(uri).GET().build();

            var response = client.send(request, HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("text/html");
            assertThat(response.body()).contains("IoT Smart Hub");
            // Check that active placeholders and lists are rendered
            assertThat(response.body()).contains("Connected & Active");
            assertThat(response.body()).contains("Stop Simulator");
            assertThat(response.body()).contains("Critical high temperature");
            assertThat(response.body()).contains("living-room-temp");

            simulator.stop();
        }

        @Test
        void shouldServeStaticAssets() throws Exception {
            var port = server.getPort();

            // 1. style.css
            var cssRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/style.css"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(cssRes.statusCode()).isEqualTo(200);
            assertThat(cssRes.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("text/css");

            // 2. htmx.min.js
            var htmxRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/vendor/htmx.min.js"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(htmxRes.statusCode()).isEqualTo(200);
            assertThat(htmxRes.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("text/javascript");

            // 3. sse.js
            var sseRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/vendor/sse.js"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(sseRes.statusCode()).isEqualTo(200);
            assertThat(sseRes.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("text/javascript");

            // 4. favicon.png
            var favRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/favicon.png"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofByteArray());
            assertThat(favRes.statusCode()).isEqualTo(200);
            assertThat(favRes.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("image/png");

            // 5. 404 Not Found
            var notFoundRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/non-existent.html"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(notFoundRes.statusCode()).isEqualTo(404);
        }

        @Test
        void shouldRejectInvalidMethods() throws Exception {
            var port = server.getPort();

            // POST / (should return 405 Method Not Allowed)
            var postRootRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/"))
                                    .POST(HttpRequest.BodyPublishers.noBody())
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(postRootRes.statusCode()).isEqualTo(405);

            // POST /api/stream (should return 405 Method Not Allowed)
            var postSseRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/api/stream"))
                                    .POST(HttpRequest.BodyPublishers.noBody())
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(postSseRes.statusCode()).isEqualTo(405);

            // GET /api/simulator/start (should return 405 Method Not Allowed)
            var getStartRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/api/simulator/start"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(getStartRes.statusCode()).isEqualTo(405);

            // GET /api/simulator/stop (should return 405 Method Not Allowed)
            var getStopRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/api/simulator/stop"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(getStopRes.statusCode()).isEqualTo(405);
        }

        @Test
        void shouldConnectToSseStream() throws Exception {
            var port = server.getPort();

            // Connect asynchronously to GET /api/stream
            var future =
                    client.sendAsync(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/api/stream"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofInputStream());

            var res = future.get();
            assertThat(res.statusCode()).isEqualTo(200);
            assertThat(res.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("text/event-stream");

            // Verify connection establishes with the ping message
            try (var is = res.body()) {
                var bytes = new byte[100];
                var read = is.read(bytes);
                var content = new String(bytes, 0, read);
                assertThat(content).contains("event: ping");
                assertThat(content).contains("connection established");
            }
        }

        @Test
        void shouldStartAndStopSimulatorViaEndpoints() throws Exception {
            var port = server.getPort();

            // 1. Start simulator via POST
            var startRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/api/simulator/start"))
                                    .POST(HttpRequest.BodyPublishers.noBody())
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(startRes.statusCode()).isEqualTo(200);
            assertThat(startRes.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("text/html");
            // Returns both controls-panel and status-badge (OOB swap)
            assertThat(startRes.body()).contains("Stop Simulator");
            assertThat(startRes.body()).contains("hx-swap-oob=\"outerHTML\"");
            assertThat(startRes.body()).contains("Connected & Active");
            assertThat(simulator.isRunning()).isTrue();

            // 2. Stop simulator via POST
            var stopRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/api/simulator/stop"))
                                    .POST(HttpRequest.BodyPublishers.noBody())
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(stopRes.statusCode()).isEqualTo(200);
            assertThat(stopRes.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("text/html");
            assertThat(stopRes.body()).contains("Start Simulator");
            assertThat(stopRes.body()).contains("hx-swap-oob=\"outerHTML\"");
            assertThat(stopRes.body()).contains("Connected & Idle");
            assertThat(simulator.isRunning()).isFalse();
        }

        @Test
        void shouldAcceptRealDeviceTelemetryViaPostEndpoint() throws Exception {
            var port = server.getPort();

            var jsonPayload =
                    "{\"sensorId\":\"esp32-bedroom-temp\",\"type\":\"TEMPERATURE\",\"value\":25.4}";
            var response =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/api/telemetry"))
                                    .header("Content-Type", "application/json")
                                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload))
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("esp32-bedroom-temp");
            assertThat(response.body()).contains("TEMPERATURE");
        }

        @Test
        void shouldServeSensorHistoryModalAndCsvExportEndpoints() throws Exception {
            var port = server.getPort();

            // 1. GET /api/sensor/history?id=living-room-temp
            var historyRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/api/sensor/history?id=living-room-temp"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(historyRes.statusCode()).isEqualTo(200);
            assertThat(historyRes.body()).contains("history-modal");
            assertThat(historyRes.body()).contains("living-room-temp");

            // 2. GET /api/modal/close
            var closeRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/api/modal/close"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(closeRes.statusCode()).isEqualTo(200);
            assertThat(closeRes.body()).isEmpty();

            // 3. GET /api/export/csv?id=living-room-temp
            var csvRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/api/export/csv?id=living-room-temp"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(csvRes.statusCode()).isEqualTo(200);
            assertThat(csvRes.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("text/csv");
            assertThat(csvRes.body()).contains("timestamp,sensor_id,type,value");

            // 4. POST /api/scenario/reset
            var resetRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/api/scenario/reset"))
                                    .POST(HttpRequest.BodyPublishers.noBody())
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(resetRes.statusCode()).isEqualTo(200);
            assertThat(resetRes.body()).contains("System Reset Complete");

            // 5. GET /api/architecture
            var archRes =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(
                                            URI.create(
                                                    "http://localhost:"
                                                            + port
                                                            + "/api/architecture"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(archRes.statusCode()).isEqualTo(200);
            assertThat(archRes.body()).contains("JDK 26 Architecture Pipeline");
        }
    }
}
