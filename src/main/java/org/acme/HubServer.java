package org.acme;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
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

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    public HubServer(int port, TelemetryAnalyzer analyzer, SensorNetworkSimulator simulator) {
        this.port = port;
        this.analyzer = analyzer;
        this.simulator = simulator;

        // Register listener to push real-time events to SSE clients
        this.analyzer.addListener(
                result -> {
                    String eventName;
                    String htmlData;

                    switch (result) {
                        case Result.Success<SensorReading, Alert>(var reading) -> {
                            eventName = "reading";
                            htmlData = renderReadingEvent(reading);
                        }
                        case Result.Failure<SensorReading, Alert>(var alert) -> {
                            eventName = "alert";
                            htmlData = renderAlertEvent(alert);
                        }
                    }

                    broadcastSseEvent(eventName, htmlData);
                });
    }

    public synchronized void start() throws IOException {
        if (server != null) {
            return;
        }

        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext("/", new StaticFileHandler());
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
        String singleLineData = data.replace("\r", "").replace("\n", "").trim();
        for (PrintWriter writer : sseClients) {
            try {
                writer.printf("event: %s%ndata: %s%n%n", eventName, singleLineData);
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

    // --- HTML Rendering & Component Helpers ---

    private static String renderStatusBadge(boolean active) {
        String indicatorClass =
                active
                        ? "w-2 h-2 rounded-full bg-emerald-500 shadow-[0_0_10px_rgba(16,185,129,0.5)] animate-pulse"
                        : "w-2 h-2 rounded-full bg-gray-400";
        String text = active ? "Connected & Active" : "Connected & Idle";
        return """
        <div id="status-badge" class="flex items-center gap-2 text-sm font-medium px-4 py-2 rounded-full bg-white/5 border border-white/10" hx-swap-oob="outerHTML">
            <div class="%s"></div>
            <span id="status-text">%s</span>
        </div>
        """
                .formatted(indicatorClass, text)
                .trim();
    }

    private static String renderControlsPanel(boolean active) {
        String startBtn =
                active
                        ? "<button id=\"btn-start\" class=\"bg-indigo-600/50 text-white/50 font-semibold text-sm px-6 py-3 rounded-lg cursor-not-allowed\" disabled>Start Simulator</button>"
                        : "<button id=\"btn-start\" class=\"bg-indigo-600 text-white font-semibold text-sm px-6 py-3 rounded-lg shadow-[0_4px_12px_rgba(99,102,241,0.2)] hover:translate-y-[-1px] hover:bg-indigo-500 hover:shadow-[0_6px_16px_rgba(99,102,241,0.45)] transition-all duration-200\" hx-post=\"/api/simulator/start\" hx-target=\"#controls-panel\" hx-swap=\"outerHTML\">Start Simulator</button>";
        String stopBtn =
                active
                        ? "<button id=\"btn-stop\" class=\"bg-red-500/10 text-red-500 border border-red-500/20 font-semibold text-sm px-6 py-3 rounded-lg hover:bg-red-500/20 transition-all duration-200\" hx-post=\"/api/simulator/stop\" hx-target=\"#controls-panel\" hx-swap=\"outerHTML\">Stop Simulator</button>"
                        : "<button id=\"btn-stop\" class=\"bg-red-500/10 text-red-500/50 border border-red-500/5 font-semibold text-sm px-6 py-3 rounded-lg cursor-not-allowed\" disabled>Stop Simulator</button>";
        return """
        <div id="controls-panel" class="flex items-center gap-4 bg-gray-900/40 border border-white/10 p-5 rounded-2xl backdrop-blur-md w-full">
            <span class="font-medium text-sm text-gray-400 mr-auto">
                Sensor Simulator Network Control:
            </span>
            %s
            %s
        </div>
        """
                .formatted(startBtn, stopBtn)
                .trim();
    }

    private static String renderReadingRow(SensorReading r, boolean isAnomalous) {
        String anomalousClass = isAnomalous ? "bg-red-500/5 text-red-300" : "";
        String typeBadgeClass =
                switch (r.type()) {
                    case TEMPERATURE ->
                            "bg-orange-500/10 text-orange-500 px-2 py-1 rounded text-xs font-semibold";
                    case HUMIDITY ->
                            "bg-blue-500/10 text-blue-500 px-2 py-1 rounded text-xs font-semibold";
                    case POWER_CONSUMPTION ->
                            "bg-yellow-500/10 text-yellow-500 px-2 py-1 rounded text-xs font-semibold";
                    case AIR_QUALITY ->
                            "bg-emerald-500/10 text-emerald-500 px-2 py-1 rounded text-xs font-semibold";
                };
        String timeStr = TIME_FORMATTER.format(r.timestamp());
        return """
        <tr class="%s">
            <td class="py-3.5 px-4 border-b border-white/5">%s</td>
            <td class="py-3.5 px-4 border-b border-white/5 font-semibold">%s</td>
            <td class="py-3.5 px-4 border-b border-white/5"><span class="%s">%s</span></td>
            <td class="py-3.5 px-4 border-b border-white/5 font-bold">%.1f %s</td>
        </tr>
        """
                .formatted(
                        anomalousClass,
                        timeStr,
                        r.sensorId(),
                        typeBadgeClass,
                        r.type().name(),
                        r.value(),
                        r.type().getUnit())
                .trim();
    }

    private static String renderAlertCard(Alert a) {
        String timeStr = TIME_FORMATTER.format(a.timestamp());
        return """
        <div class="bg-red-500/5 border border-red-500/20 rounded-xl p-4 text-sm flex flex-col gap-2 animate-[slideIn_0.3s_ease-out]">
            <div class="flex justify-between text-red-500 font-semibold text-xs uppercase tracking-wider">
                <span>%s</span>
                <span>Anomaly</span>
            </div>
            <div class="text-red-300 leading-relaxed">%s</div>
            <div class="text-xs text-gray-400 text-right">%s</div>
        </div>
        """
                .formatted(a.sensorId(), a.message(), timeStr)
                .trim();
    }

    // --- Dynamic HTMX Event Generators ---

    private String renderReadingEvent(SensorReading r) {
        // 1. Table row to append to live log
        String tableRowHtml = renderReadingRow(r, false);

        // 2. Out-of-band updates for the card value and moving average
        String valOob =
                """
        <div id="val-%s" hx-swap-oob="innerHTML">%.1f</div>
        """
                        .formatted(r.sensorId(), r.value())
                        .trim();

        double movingAvg = analyzer.getMovingAverage(r.sensorId());
        String avgVal =
                Double.isNaN(movingAvg) || movingAvg == 0.0 ? "--" : "%.1f".formatted(movingAvg);
        String avgOob =
                """
        <span id="avg-%s" hx-swap-oob="innerHTML">%s</span>
        """
                        .formatted(r.sensorId(), avgVal)
                        .trim();

        return tableRowHtml + valOob + avgOob;
    }

    private static String renderAlertEvent(Alert a) {
        // 1. Alert Card to prepend to sidebar
        String cardHtml = renderAlertCard(a);

        // 2. Table row representing the alert in the live log (colored red)
        SensorReading placeholderReading =
                new SensorReading(
                        a.sensorId(), a.type(), extractValueFromAlert(a.message()), a.timestamp());
        String rowHtml = renderReadingRow(placeholderReading, true);

        return cardHtml + rowHtml;
    }

    private static double extractValueFromAlert(String message) {
        try {
            java.util.regex.Matcher matcher =
                    java.util.regex.Pattern.compile("[-+]?\\d*\\.\\d+|\\d+").matcher(message);
            if (matcher.find()) {
                return Double.parseDouble(matcher.group());
            }
        } catch (Exception ignored) {
        }
        return 0.0;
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

            // For dynamic rendering of index.html
            if (path.equals("/index.html")) {
                try (InputStream is = HubServer.class.getResourceAsStream("/web/index.html")) {
                    if (is == null) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    String rawHtml = new String(is.readAllBytes(), StandardCharsets.UTF_8);

                    // Render current state dynamically
                    boolean active = simulator.isRunning();
                    String renderedHtml =
                            rawHtml.replace("${status_badge}", renderStatusBadge(active))
                                    .replace("${controls_panel}", renderControlsPanel(active))
                                    .replace(
                                            "${val_living_room_temp}",
                                            formatVal("living-room-temp"))
                                    .replace(
                                            "${avg_living_room_temp}",
                                            formatAvg("living-room-temp"))
                                    .replace("${val_kitchen_temp}", formatVal("kitchen-temp"))
                                    .replace("${avg_kitchen_temp}", formatAvg("kitchen-temp"))
                                    .replace(
                                            "${val_bathroom_humidity}",
                                            formatVal("bathroom-humidity"))
                                    .replace(
                                            "${avg_bathroom_humidity}",
                                            formatAvg("bathroom-humidity"))
                                    .replace(
                                            "${val_main_power_meter}",
                                            formatVal("main-power-meter"))
                                    .replace(
                                            "${avg_main_power_meter}",
                                            formatAvg("main-power-meter"))
                                    .replace("${val_living_room_aqi}", formatVal("living-room-aqi"))
                                    .replace("${avg_living_room_aqi}", formatAvg("living-room-aqi"))
                                    .replace("${log_table_body}", renderLogTableBody())
                                    .replace("${alerts_list}", renderAlertsList());

                    byte[] bytes = renderedHtml.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
                    exchange.sendResponseHeaders(200, bytes.length);
                    try (OutputStream os = exchange.getResponseBody()) {
                        os.write(bytes);
                    }
                }
            } else {
                // Return any other static file (if added in the future, e.g. images, favicon)
                try (InputStream is = HubServer.class.getResourceAsStream("/web" + path)) {
                    if (is == null) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    byte[] bytes = is.readAllBytes();
                    String contentType =
                            switch (path) {
                                case String p when p.endsWith(".html") ->
                                        "text/html; charset=utf-8";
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

        private String formatVal(String sensorId) {
            List<SensorReading> readings = analyzer.getRecentReadings();
            return readings.stream()
                    .filter(r -> r.sensorId().equals(sensorId))
                    .findFirst()
                    .map(r -> "%.1f".formatted(r.value()))
                    .orElse("--");
        }

        private String formatAvg(String sensorId) {
            double avg = analyzer.getMovingAverage(sensorId);
            return Double.isNaN(avg) || avg == 0.0 ? "--" : "%.1f".formatted(avg);
        }

        private String renderLogTableBody() {
            List<SensorReading> readings = analyzer.getRecentReadings();
            if (readings.isEmpty()) {
                return "<tr><td colspan=\"4\" class=\"text-center text-gray-500 py-6\">Waiting for data stream...</td></tr>";
            }
            // Reverse list to display newest first
            return readings.stream()
                    .map(r -> renderReadingRow(r, false))
                    .collect(
                            Collectors.collectingAndThen(
                                    Collectors.toList(),
                                    list -> {
                                        java.util.Collections.reverse(list);
                                        return list.stream();
                                    }))
                    .collect(Collectors.joining());
        }

        private String renderAlertsList() {
            List<Alert> alerts = analyzer.getActiveAlerts();
            if (alerts.isEmpty()) {
                return "<div class=\"text-gray-400 text-sm text-center py-8\" id=\"no-alerts-placeholder\">All systems nominal. No anomalies detected.</div>";
            }
            // Reverse list to display newest first
            return alerts.stream()
                    .map(HubServer::renderAlertCard)
                    .collect(
                            Collectors.collectingAndThen(
                                    Collectors.toList(),
                                    list -> {
                                        java.util.Collections.reverse(list);
                                        return list.stream();
                                    }))
                    .collect(Collectors.joining());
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
            exchange.sendResponseHeaders(200, 0);

            PrintWriter writer =
                    new PrintWriter(exchange.getResponseBody(), true, StandardCharsets.UTF_8);
            sseClients.add(writer);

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

            // Return updated control panel fragment, plus the status badge OOB update
            String response = renderControlsPanel(true) + "\n" + renderStatusBadge(true);
            byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, responseBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBytes);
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

            // Return updated control panel fragment, plus the status badge OOB update
            String response = renderControlsPanel(false) + "\n" + renderStatusBadge(false);
            byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, responseBytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBytes);
            }
        }
    }
}
