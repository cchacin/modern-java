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
        }

        @Test
        void shouldServeSimulatorStatusAsJson() throws Exception {
            URI uri = URI.create("http://localhost:" + server.getPort() + "/api/status");
            HttpRequest request = HttpRequest.newBuilder().uri(uri).GET().build();

            HttpResponse<String> response =
                    client.send(request, HttpResponse.BodyHandlers.ofString());

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("Content-Type"))
                    .isPresent()
                    .get()
                    .asString()
                    .contains("application/json");
            assertThat(response.body()).contains("\"simulatorRunning\":");
            assertThat(response.body()).contains("\"readings\":");
            assertThat(response.body()).contains("\"alerts\":");
        }

        @Test
        void shouldStartAndStopSimulatorViaEndpoints() throws Exception {
            int port = server.getPort();

            // 1. Initial status: false
            HttpResponse<String> status1 =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/api/status"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(status1.body()).contains("\"simulatorRunning\": false");

            // 2. Start simulator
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
            assertThat(startRes.body()).contains("\"status\":\"started\"");

            // 3. Status is now true
            HttpResponse<String> status2 =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/api/status"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(status2.body()).contains("\"simulatorRunning\": true");

            // 4. Stop simulator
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
            assertThat(stopRes.body()).contains("\"status\":\"stopped\"");

            // 5. Status is now false again
            HttpResponse<String> status3 =
                    client.send(
                            HttpRequest.newBuilder()
                                    .uri(URI.create("http://localhost:" + port + "/api/status"))
                                    .GET()
                                    .build(),
                            HttpResponse.BodyHandlers.ofString());
            assertThat(status3.body()).contains("\"simulatorRunning\": false");
        }
    }
}
