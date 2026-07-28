package org.acme.test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.acme.HubServer;
import org.acme.SensorNetworkSimulator;
import org.acme.TelemetryAnalyzer;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class HubServerTest implements WithAssertions {

    private TelemetryAnalyzer analyzer;
    private SensorNetworkSimulator simulator;
    private HubServer server;
    private HttpClient client;

    @BeforeEach
    void setUp() throws IOException {
        analyzer = new TelemetryAnalyzer();
        simulator = new SensorNetworkSimulator(analyzer);
        // Bind to ephemeral port 0
        server = new HubServer(0, analyzer, simulator);
        server.start();
        client = HttpClient.newHttpClient();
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
            URI uri = URI.create("http://localhost:" + server.getPort() + "/");
            HttpRequest request = HttpRequest.newBuilder().uri(uri).GET().build();

            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("text/html");
            assertThat(response.body()).contains("IoT Smart Hub");
            // Check that placeholders are resolved
            assertThat(response.body()).contains("Connected & Idle");
            assertThat(response.body()).contains("Start Simulator");
        }

        @Test
        void shouldStartAndStopSimulatorViaEndpoints() throws Exception {
            int port = server.getPort();

            // 1. Start simulator via POST
            HttpResponse<String> startRes =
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
            HttpResponse<String> stopRes =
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
    }
}
