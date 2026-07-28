package org.acme;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

public final class HubServer {

    private final int port;
    private final TelemetryAnalyzer analyzer;
    private final SensorNetworkSimulator simulator;
    private HttpServer server;
    private final List<PrintWriter> sseClients = new CopyOnWriteArrayList<>();

    public HubServer(int port, TelemetryAnalyzer analyzer, SensorNetworkSimulator simulator) {
        this.port = port;
        this.analyzer = analyzer;
        this.simulator = simulator;

        // Register listener to push real-time events to SSE clients
        this.analyzer.addListener(
                result -> {
                    String eventName;
                    String jsonData;

                    switch (result) {
                        case Result.Success<SensorReading, Alert>(var reading) -> {
                            eventName = "reading";
                            jsonData = formatReadingJson(reading);
                        }
                        case Result.Failure<SensorReading, Alert>(var alert) -> {
                            eventName = "alert";
                            jsonData = formatAlertJson(alert);
                        }
                    }

                    broadcastSseEvent(eventName, jsonData);
                });
    }

    public synchronized void start() throws IOException {
        if (server != null) {
            return;
        }

        server = HttpServer.create(new InetSocketAddress(port), 0);

        // Key Modern Java configuration: Expose Executor using Virtual Thread Per Task
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        // Setup handlers
        server.createContext("/", new StaticFileHandler());
        server.createContext("/api/status", new StatusHandler());
        server.createContext("/api/stream", new SseHandler());
        server.createContext("/api/simulator/start", new SimulatorStartHandler());
        server.createContext("/api/simulator/stop", new SimulatorStopHandler());

        server.start();
        System.out.printf("Hub Server started on port %d utilizing Virtual Threads%n", port);
    }

    public synchronized void stop() {
        if (server == null) {
            return;
        }

        // Close all SSE streams
        for (PrintWriter writer : sseClients) {
            try {
                writer.close();
            } catch (Exception ignored) {
            }
        }
        sseClients.clear();

        server.stop(1);
        server = null;
        System.out.println("Hub Server stopped.");
    }

    public int getPort() {
        return server != null ? server.getAddress().getPort() : port;
    }

    private void broadcastSseEvent(String eventName, String data) {
        List<PrintWriter> brokenClients = new CopyOnWriteArrayList<>();
        for (PrintWriter writer : sseClients) {
            try {
                writer.printf("event: %s%ndata: %s%n%n", eventName, data.replace("\n", "").trim());
                writer.flush();
                if (writer.checkError()) {
                    brokenClients.add(writer);
                }
            } catch (Exception e) {
                brokenClients.add(writer);
            }
        }
        sseClients.removeAll(brokenClients);
    }

    // --- JSON Formatting Helpers ---
    private static String formatReadingJson(SensorReading r) {
        return """
        {"sensorId":"%s","type":"%s","value":%.2f,"unit":"%s","timestamp":"%s"}
        """
                .formatted(
                        r.sensorId(),
                        r.type().name(),
                        r.value(),
                        r.type().getUnit(),
                        r.timestamp().toString())
                .trim();
    }

    private static String formatAlertJson(Alert a) {
        return """
        {"sensorId":"%s","type":"%s","message":"%s","unit":"%s","timestamp":"%s"}
        """
                .formatted(
                        a.sensorId(),
                        a.type().name(),
                        a.message().replace("\"", "\\\""),
                        a.type().getUnit(),
                        a.timestamp().toString())
                .trim();
    }

    // --- HTTP Handlers ---

    private class StaticFileHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            if (path.equals("/")) {
                path = "/index.html";
            }

            try (var is = HubServer.class.getResourceAsStream("/web" + path)) {
                if (is == null) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                byte[] bytes = is.readAllBytes();
                String contentType =
                        switch (path) {
                            case String p when p.endsWith(".html") -> "text/html; charset=utf-8";
                            case String p when p.endsWith(".css") -> "text/css; charset=utf-8";
                            case String p when p.endsWith(".js") ->
                                    "text/javascript; charset=utf-8";
                            default -> "application/octet-stream";
                        };
                exchange.getResponseHeaders().set("Content-Type", contentType);
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
        }
    }

    private class StatusHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            List<SensorReading> readings = analyzer.getRecentReadings();
            List<Alert> alerts = analyzer.getActiveAlerts();

            // Unique sensor ids list
            var sensorIds = readings.stream().map(SensorReading::sensorId).distinct().toList();

            String readingsJson =
                    readings.stream()
                            .map(HubServer::formatReadingJson)
                            .collect(Collectors.joining(","));

            String alertsJson =
                    alerts.stream()
                            .map(HubServer::formatAlertJson)
                            .collect(Collectors.joining(","));

            String averagesJson =
                    sensorIds.stream()
                            .map(id -> "\"%s\":%.2f".formatted(id, analyzer.getMovingAverage(id)))
                            .collect(Collectors.joining(","));

            String response =
                    """
            {
              "simulatorRunning": %b,
              "readings": [%s],
              "alerts": [%s],
              "movingAverages": {%s}
            }
            """
                            .formatted(
                                    simulator.isRunning(), readingsJson, alertsJson, averagesJson);

            byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, responseBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBytes);
            }
        }
    }

    private class SseHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.getResponseHeaders().set("Connection", "keep-alive");
            exchange.sendResponseHeaders(200, 0); // chunked transfer

            PrintWriter writer =
                    new PrintWriter(exchange.getResponseBody(), true, StandardCharsets.UTF_8);
            sseClients.add(writer);

            // Keep connection alive (virtual thread blocks here until client disconnects)
            writer.printf("event: ping%ndata: connection established%n%n");
            writer.flush();
        }
    }

    private class SimulatorStartHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            simulator.start();
            byte[] response = "{\"status\":\"started\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        }
    }

    private class SimulatorStopHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            simulator.stop();
            byte[] response = "{\"status\":\"stopped\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(response);
            }
        }
    }
}
