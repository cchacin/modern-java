package org.acme;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public final class HubServer {

    private static final Logger LOGGER = System.getLogger(HubServer.class.getName());

    private final int port;
    private final Supplier<List<SensorReading>> recentReadingsSupplier;
    private final Function<String, Double> movingAverageCalculator;
    private final Function<String, Double> predictionCalculator;
    private final BiFunction<String, Integer, double[]> recentHistorySupplier;
    private final Supplier<List<Alert>> activeAlertsSupplier;
    private final BooleanSupplier simulatorRunningChecker;
    private final Runnable simulatorStarter;
    private final Runnable simulatorStopper;
    private HttpServer server;
    private final List<PrintWriter> sseClients = new CopyOnWriteArrayList<>();

    private static final DateTimeFormatter TIME_FORMATTER =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    // --- HTML Templates loaded from Classpath ---
    private static final LazyConstant<String> STATUS_BADGE_TEMPLATE =
            LazyConstant.of(() -> loadTemplate("status_badge.html"));
    private static final LazyConstant<String> CONTROLS_PANEL_TEMPLATE =
            LazyConstant.of(() -> loadTemplate("controls_panel.html"));
    private static final LazyConstant<String> READING_ROW_TEMPLATE =
            LazyConstant.of(() -> loadTemplate("reading_row.html"));
    private static final LazyConstant<String> ALERT_CARD_TEMPLATE =
            LazyConstant.of(() -> loadTemplate("alert_card.html"));
    private static final LazyConstant<String> READING_EVENT_TEMPLATE =
            LazyConstant.of(() -> loadTemplate("reading_event.html"));
    private static final LazyConstant<String> ALERT_EVENT_TEMPLATE =
            LazyConstant.of(() -> loadTemplate("alert_event.html"));

    private static String loadTemplate(String filename) {
        try (var is = HubServer.class.getResourceAsStream("/web/" + filename)) {
            if (is == null) {
                throw new RuntimeException(
                        "Required HTML template file not found in resources: " + filename);
            }
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Error loading HTML template resource: " + filename, e);
        }
    }

    public HubServer(
            int port,
            Supplier<List<SensorReading>> recentReadingsSupplier,
            Function<String, Double> movingAverageCalculator,
            Function<String, Double> predictionCalculator,
            BiFunction<String, Integer, double[]> recentHistorySupplier,
            Supplier<List<Alert>> activeAlertsSupplier,
            BooleanSupplier simulatorRunningChecker,
            Runnable simulatorStarter,
            Runnable simulatorStopper) {
        this.port = port;
        this.recentReadingsSupplier =
                Objects.requireNonNull(
                        recentReadingsSupplier, "recentReadingsSupplier cannot be null");
        this.movingAverageCalculator =
                Objects.requireNonNull(
                        movingAverageCalculator, "movingAverageCalculator cannot be null");
        this.predictionCalculator =
                Objects.requireNonNull(predictionCalculator, "predictionCalculator cannot be null");
        this.recentHistorySupplier =
                Objects.requireNonNull(
                        recentHistorySupplier, "recentHistorySupplier cannot be null");
        this.activeAlertsSupplier =
                Objects.requireNonNull(activeAlertsSupplier, "activeAlertsSupplier cannot be null");
        this.simulatorRunningChecker =
                Objects.requireNonNull(
                        simulatorRunningChecker, "simulatorRunningChecker cannot be null");
        this.simulatorStarter =
                Objects.requireNonNull(simulatorStarter, "simulatorStarter cannot be null");
        this.simulatorStopper =
                Objects.requireNonNull(simulatorStopper, "simulatorStopper cannot be null");
    }

    public void onIngestionEvent(Result<SensorReading, Alert> result) {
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
    }

    public synchronized void start() throws IOException {
        if (server != null) {
            return;
        }

        server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        server.createContext(
                "/",
                new StaticFileHandler(
                        recentReadingsSupplier,
                        movingAverageCalculator,
                        predictionCalculator,
                        recentHistorySupplier,
                        activeAlertsSupplier,
                        simulatorRunningChecker));
        server.createContext("/api/stream", new SseHandler(sseClients));
        server.createContext("/api/simulator/start", new SimulatorStartHandler(simulatorStarter));
        server.createContext("/api/simulator/stop", new SimulatorStopHandler(simulatorStopper));

        server.start();
        LOGGER.log(
                Level.INFO, "Hub Server started on port {0} utilizing Virtual Threads", getPort());
    }

    public synchronized void stop() {
        if (server == null) {
            return;
        }

        for (var writer : sseClients) {
            try {
                writer.close();
            } catch (Exception ignored) {
            }
        }
        sseClients.clear();

        server.stop(1);
        server = null;
        LOGGER.log(Level.INFO, "Hub Server stopped.");
    }

    public int getPort() {
        return server != null ? server.getAddress().getPort() : port;
    }

    private void broadcastSseEvent(String eventName, String data) {
        var brokenClients = new CopyOnWriteArrayList<PrintWriter>();
        var singleLineData = data.replace("\r", "").replace("\n", "").trim();
        for (var writer : sseClients) {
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
        var indicatorClass =
                active
                        ? "w-2 h-2 rounded-full bg-emerald-500 shadow-[0_0_10px_rgba(16,185,129,0.5)] animate-pulse"
                        : "w-2 h-2 rounded-full bg-gray-400";
        var text = active ? "Connected & Active" : "Connected & Idle";
        return STATUS_BADGE_TEMPLATE
                .get()
                .replace("${indicator_class}", indicatorClass)
                .replace("${status_text}", text)
                .trim();
    }

    private static String renderControlsPanel(boolean active) {
        var startBtn =
                active
                        ? "<button id=\"btn-start\" class=\"bg-indigo-600/50 text-white/50 font-semibold text-sm px-6 py-3 rounded-lg cursor-not-allowed\" disabled>Start Simulator</button>"
                        : "<button id=\"btn-start\" class=\"bg-indigo-600 text-white font-semibold text-sm px-6 py-3 rounded-lg shadow-[0_4px_12px_rgba(99,102,241,0.2)] hover:translate-y-[-1px] hover:bg-indigo-500 hover:shadow-[0_6px_16px_rgba(99,102,241,0.45)] transition-all duration-200\" hx-post=\"/api/simulator/start\" hx-target=\"#controls-panel\" hx-swap=\"outerHTML\">Start Simulator</button>";
        var stopBtn =
                active
                        ? "<button id=\"btn-stop\" class=\"bg-red-500/10 text-red-500 border border-red-500/20 font-semibold text-sm px-6 py-3 rounded-lg hover:bg-red-500/20 transition-all duration-200\" hx-post=\"/api/simulator/stop\" hx-target=\"#controls-panel\" hx-swap=\"outerHTML\">Stop Simulator</button>"
                        : "<button id=\"btn-stop\" class=\"bg-red-500/10 text-red-500/50 border border-red-500/5 font-semibold text-sm px-6 py-3 rounded-lg cursor-not-allowed\" disabled>Stop Simulator</button>";
        return CONTROLS_PANEL_TEMPLATE
                .get()
                .replace("${start_button}", startBtn)
                .replace("${stop_button}", stopBtn)
                .trim();
    }

    private static String renderReadingRow(SensorReading r, boolean isAnomalous) {
        var anomalousClass = isAnomalous ? "bg-red-500/5 text-red-300" : "";
        var typeBadgeClass =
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
        var timeStr = TIME_FORMATTER.format(r.timestamp());
        return READING_ROW_TEMPLATE
                .get()
                .replace("${anomalous_class}", anomalousClass)
                .replace("${time}", timeStr)
                .replace("${sensor_id}", r.sensorId())
                .replace("${type_badge_class}", typeBadgeClass)
                .replace("${type_name}", r.type().name())
                .replace("${value}", "%.1f".formatted(r.value()))
                .replace("${unit}", r.type().getUnit())
                .trim();
    }

    private static String renderAlertCard(Alert a) {
        var timeStr = TIME_FORMATTER.format(a.timestamp());
        return ALERT_CARD_TEMPLATE
                .get()
                .replace("${sensor_id}", a.sensorId())
                .replace("${message}", a.message())
                .replace("${time}", timeStr)
                .trim();
    }

    // --- Dynamic HTMX Event Generators ---

    private String renderReadingEvent(SensorReading r) {
        var rowHtml = renderReadingRow(r, false);
        var movingAvg = movingAverageCalculator.apply(r.sensorId());
        var avgVal =
                Double.isNaN(movingAvg) || movingAvg == 0.0 ? "--" : "%.1f".formatted(movingAvg);
        var predicted = predictionCalculator.apply(r.sensorId());
        var predVal =
                Double.isNaN(predicted) || predicted == 0.0 ? "--" : "%.1f".formatted(predicted);
        var trendArrow = renderTrendArrow(r, predicted);

        var historyPoints = recentHistorySupplier.apply(r.sensorId(), 15);
        var sparklineSvg = SvgSparkline.generate(historyPoints, getSparklineColor(r.type()));

        return READING_EVENT_TEMPLATE
                .get()
                .replace("${reading_row}", rowHtml)
                .replace("${sensor_id}", r.sensorId())
                .replace("${value}", "%.1f".formatted(r.value()))
                .replace("${moving_avg}", avgVal)
                .replace("${predicted_next}", predVal)
                .replace("${trend_arrow}", trendArrow)
                .replace("${sparkline}", sparklineSvg)
                .trim();
    }

    private String renderCardOobUpdates(SensorReading r) {
        var movingAvg = movingAverageCalculator.apply(r.sensorId());
        var avgVal =
                Double.isNaN(movingAvg) || movingAvg == 0.0 ? "--" : "%.1f".formatted(movingAvg);
        var predicted = predictionCalculator.apply(r.sensorId());
        var predVal =
                Double.isNaN(predicted) || predicted == 0.0 ? "--" : "%.1f".formatted(predicted);
        var trendArrow = renderTrendArrow(r, predicted);

        var historyPoints = recentHistorySupplier.apply(r.sensorId(), 15);
        var sparklineSvg = SvgSparkline.generate(historyPoints, getSparklineColor(r.type()));

        return """
                <div id="val-%s" hx-swap-oob="innerHTML">%.1f</div>
                <span id="avg-%s" hx-swap-oob="innerHTML">%s</span>
                <span id="pred-%s" hx-swap-oob="innerHTML">%s</span>
                <div id="trend-%s" hx-swap-oob="innerHTML">%s</div>
                <div id="chart-%s" hx-swap-oob="innerHTML">%s</div>
                """
                .formatted(
                        r.sensorId(),
                        r.value(),
                        r.sensorId(),
                        avgVal,
                        r.sensorId(),
                        predVal,
                        r.sensorId(),
                        trendArrow,
                        r.sensorId(),
                        sparklineSvg)
                .trim();
    }

    private String renderAlertEvent(Alert a) {
        var cardHtml = renderAlertCard(a);
        var placeholderReading =
                new SensorReading(
                        a.sensorId(), a.type(), extractValueFromAlert(a.message()), a.timestamp());
        var rowHtml = renderReadingRow(placeholderReading, true);
        var oobUpdates = renderCardOobUpdates(placeholderReading);

        return ALERT_EVENT_TEMPLATE
                        .get()
                        .replace("${alert_card}", cardHtml)
                        .replace(
                                "${reading_row}",
                                "<tbody hx-swap-oob=\"afterbegin:#log-body\">"
                                        + rowHtml
                                        + "</tbody>")
                        .trim()
                + "\n"
                + oobUpdates
                + "\n<div id=\"no-alerts-placeholder\" hx-swap-oob=\"outerHTML\"></div>";
    }

    private static double extractValueFromAlert(String message) {
        try {
            var matcher = Pattern.compile("[-+]?\\d*\\.\\d+|\\d+").matcher(message);
            if (matcher.find()) {
                return Double.parseDouble(matcher.group());
            }
        } catch (Exception ignored) {
        }
        return 0.0;
    }

    private static String renderTrendArrow(SensorReading r, double predicted) {
        if (Double.isNaN(predicted) || Math.abs(predicted - r.value()) < 0.05) {
            return "<span class=\"text-xl font-bold text-gray-400\">→</span>";
        }

        boolean rising = predicted > r.value();
        return switch (r.type()) {
            case TEMPERATURE ->
                    rising
                            ? "<span class=\"text-xl font-bold text-orange-500 animate-pulse\">↑</span>"
                            : "<span class=\"text-xl font-bold text-blue-500 animate-pulse\">↓</span>";
            case HUMIDITY ->
                    rising
                            ? "<span class=\"text-xl font-bold text-blue-500 animate-pulse\">↑</span>"
                            : "<span class=\"text-xl font-bold text-emerald-500 animate-pulse\">↓</span>";
            case POWER_CONSUMPTION ->
                    rising
                            ? "<span class=\"text-xl font-bold text-yellow-500 animate-pulse\">↑</span>"
                            : "<span class=\"text-xl font-bold text-gray-500 animate-pulse\">↓</span>";
            case AIR_QUALITY ->
                    rising
                            ? "<span class=\"text-xl font-bold text-red-500 animate-pulse\">↑</span>"
                            : "<span class=\"text-xl font-bold text-emerald-500 animate-pulse\">↓</span>";
        };
    }

    private static String getSparklineColor(SensorType type) {
        return switch (type) {
            case TEMPERATURE -> "#f97316";
            case HUMIDITY -> "#3b82f6";
            case POWER_CONSUMPTION -> "#eab308";
            case AIR_QUALITY -> "#10b981";
        };
    }

    // --- HTTP Handlers ---

    private static class StaticFileHandler implements HttpHandler {
        private final Supplier<List<SensorReading>> recentReadingsSupplier;
        private final Function<String, Double> movingAverageCalculator;
        private final Function<String, Double> predictionCalculator;
        private final BiFunction<String, Integer, double[]> recentHistorySupplier;
        private final Supplier<List<Alert>> activeAlertsSupplier;
        private final BooleanSupplier simulatorRunningChecker;

        public StaticFileHandler(
                Supplier<List<SensorReading>> recentReadingsSupplier,
                Function<String, Double> movingAverageCalculator,
                Function<String, Double> predictionCalculator,
                BiFunction<String, Integer, double[]> recentHistorySupplier,
                Supplier<List<Alert>> activeAlertsSupplier,
                BooleanSupplier simulatorRunningChecker) {
            this.recentReadingsSupplier =
                    Objects.requireNonNull(
                            recentReadingsSupplier, "recentReadingsSupplier cannot be null");
            this.movingAverageCalculator =
                    Objects.requireNonNull(
                            movingAverageCalculator, "movingAverageCalculator cannot be null");
            this.predictionCalculator =
                    Objects.requireNonNull(
                            predictionCalculator, "predictionCalculator cannot be null");
            this.recentHistorySupplier =
                    Objects.requireNonNull(
                            recentHistorySupplier, "recentHistorySupplier cannot be null");
            this.activeAlertsSupplier =
                    Objects.requireNonNull(
                            activeAlertsSupplier, "activeAlertsSupplier cannot be null");
            this.simulatorRunningChecker =
                    Objects.requireNonNull(
                            simulatorRunningChecker, "simulatorRunningChecker cannot be null");
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            var path = exchange.getRequestURI().getPath();
            if (path.equals("/")) {
                path = "/index.html";
            }

            // For dynamic rendering of index.html
            if (path.equals("/index.html")) {
                try (var is = HubServer.class.getResourceAsStream("/web/index.html")) {
                    if (is == null) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    var rawHtml = new String(is.readAllBytes(), StandardCharsets.UTF_8);

                    // Render current state dynamically
                    var active = simulatorRunningChecker.getAsBoolean();
                    var renderedHtml =
                            rawHtml.replace("${status_badge}", renderStatusBadge(active))
                                    .replace("${controls_panel}", renderControlsPanel(active))
                                    .replace(
                                            "${val_living_room_temp}",
                                            formatVal("living-room-temp"))
                                    .replace(
                                            "${avg_living_room_temp}",
                                            formatAvg("living-room-temp"))
                                    .replace(
                                            "${pred_living_room_temp}",
                                            formatPred("living-room-temp"))
                                    .replace(
                                            "${trend_living_room_temp}",
                                            formatTrend("living-room-temp"))
                                    .replace(
                                            "${sparkline_living_room_temp}",
                                            formatSparkline(
                                                    "living-room-temp", SensorType.TEMPERATURE))
                                    .replace("${val_kitchen_temp}", formatVal("kitchen-temp"))
                                    .replace("${avg_kitchen_temp}", formatAvg("kitchen-temp"))
                                    .replace("${pred_kitchen_temp}", formatPred("kitchen-temp"))
                                    .replace("${trend_kitchen_temp}", formatTrend("kitchen-temp"))
                                    .replace(
                                            "${sparkline_kitchen_temp}",
                                            formatSparkline("kitchen-temp", SensorType.TEMPERATURE))
                                    .replace(
                                            "${val_bathroom_humidity}",
                                            formatVal("bathroom-humidity"))
                                    .replace(
                                            "${avg_bathroom_humidity}",
                                            formatAvg("bathroom-humidity"))
                                    .replace(
                                            "${pred_bathroom_humidity}",
                                            formatPred("bathroom-humidity"))
                                    .replace(
                                            "${trend_bathroom_humidity}",
                                            formatTrend("bathroom-humidity"))
                                    .replace(
                                            "${sparkline_bathroom_humidity}",
                                            formatSparkline(
                                                    "bathroom-humidity", SensorType.HUMIDITY))
                                    .replace(
                                            "${val_main_power_meter}",
                                            formatVal("main-power-meter"))
                                    .replace(
                                            "${avg_main_power_meter}",
                                            formatAvg("main-power-meter"))
                                    .replace(
                                            "${pred_main_power_meter}",
                                            formatPred("main-power-meter"))
                                    .replace(
                                            "${trend_main_power_meter}",
                                            formatTrend("main-power-meter"))
                                    .replace(
                                            "${sparkline_main_power_meter}",
                                            formatSparkline(
                                                    "main-power-meter",
                                                    SensorType.POWER_CONSUMPTION))
                                    .replace("${val_living_room_aqi}", formatVal("living-room-aqi"))
                                    .replace("${avg_living_room_aqi}", formatAvg("living-room-aqi"))
                                    .replace(
                                            "${pred_living_room_aqi}",
                                            formatPred("living-room-aqi"))
                                    .replace(
                                            "${trend_living_room_aqi}",
                                            formatTrend("living-room-aqi"))
                                    .replace(
                                            "${sparkline_living_room_aqi}",
                                            formatSparkline(
                                                    "living-room-aqi", SensorType.AIR_QUALITY))
                                    .replace("${log_table_body}", renderLogTableBody())
                                    .replace("${alerts_list}", renderAlertsList());

                    var bytes = renderedHtml.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
                    exchange.sendResponseHeaders(200, bytes.length);
                    try (var os = exchange.getResponseBody()) {
                        os.write(bytes);
                    }
                }
            } else {
                // Return any other static file (if added in the future, e.g. images, favicon)
                try (var is = HubServer.class.getResourceAsStream("/web" + path)) {
                    if (is == null) {
                        exchange.sendResponseHeaders(404, -1);
                        return;
                    }
                    var bytes = is.readAllBytes();
                    var contentType =
                            switch (path) {
                                case String p when p.endsWith(".html") ->
                                        "text/html; charset=utf-8";
                                case String p when p.endsWith(".css") -> "text/css; charset=utf-8";
                                case String p when p.endsWith(".js") ->
                                        "text/javascript; charset=utf-8";
                                case String p when p.endsWith(".png") -> "image/png";
                                default -> "application/octet-stream";
                            };
                    exchange.getResponseHeaders().set("Content-Type", contentType);
                    exchange.sendResponseHeaders(200, bytes.length);
                    try (var os = exchange.getResponseBody()) {
                        os.write(bytes);
                    }
                }
            }
        }

        private String formatVal(String sensorId) {
            var readings = recentReadingsSupplier.get();
            return readings.stream()
                    .filter(r -> r.sensorId().equals(sensorId))
                    .findFirst()
                    .map(r -> "%.1f".formatted(r.value()))
                    .orElse("--");
        }

        private String formatAvg(String sensorId) {
            var avg = movingAverageCalculator.apply(sensorId);
            return Double.isNaN(avg) || avg == 0.0 ? "--" : "%.1f".formatted(avg);
        }

        private String formatPred(String sensorId) {
            var pred = predictionCalculator.apply(sensorId);
            return Double.isNaN(pred) || pred == 0.0 ? "--" : "%.1f".formatted(pred);
        }

        private String formatTrend(String sensorId) {
            var readings = recentReadingsSupplier.get();
            var latest =
                    readings.stream()
                            .filter(r -> r.sensorId().equals(sensorId))
                            .findFirst()
                            .orElse(null);
            if (latest == null) {
                return "<span class=\"text-xl font-bold text-gray-400\">→</span>";
            }
            var pred = predictionCalculator.apply(sensorId);
            return renderTrendArrow(latest, pred);
        }

        private String formatSparkline(String sensorId, SensorType type) {
            var historyPoints = recentHistorySupplier.apply(sensorId, 15);
            return SvgSparkline.generate(historyPoints, getSparklineColor(type));
        }

        private String renderLogTableBody() {
            var readings = recentReadingsSupplier.get();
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
                                        Collections.reverse(list);
                                        return list.stream();
                                    }))
                    .collect(Collectors.joining());
        }

        private String renderAlertsList() {
            var alerts = activeAlertsSupplier.get();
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
                                        Collections.reverse(list);
                                        return list.stream();
                                    }))
                    .collect(Collectors.joining());
        }
    }

    private static class SseHandler implements HttpHandler {
        private final List<PrintWriter> sseClients;

        public SseHandler(List<PrintWriter> sseClients) {
            this.sseClients = Objects.requireNonNull(sseClients, "sseClients list cannot be null");
        }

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

            var writer = new PrintWriter(exchange.getResponseBody(), true, StandardCharsets.UTF_8);
            sseClients.add(writer);

            writer.printf("event: ping%ndata: connection established%n%n");
            writer.flush();
        }
    }

    private static class SimulatorStartHandler implements HttpHandler {
        private final Runnable simulatorStarter;

        public SimulatorStartHandler(Runnable simulatorStarter) {
            this.simulatorStarter =
                    Objects.requireNonNull(simulatorStarter, "Simulator starter cannot be null");
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            simulatorStarter.run();

            // Return updated control panel fragment, plus the status badge OOB update
            var response = renderControlsPanel(true) + "\n" + renderStatusBadge(true);
            var responseBytes = response.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, responseBytes.length);
            try (var os = exchange.getResponseBody()) {
                os.write(responseBytes);
            }
        }
    }

    private static class SimulatorStopHandler implements HttpHandler {
        private final Runnable simulatorStopper;

        public SimulatorStopHandler(Runnable simulatorStopper) {
            this.simulatorStopper =
                    Objects.requireNonNull(simulatorStopper, "Simulator stopper cannot be null");
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            simulatorStopper.run();

            // Return updated control panel fragment, plus the status badge OOB update
            var response = renderControlsPanel(false) + "\n" + renderStatusBadge(false);
            var responseBytes = response.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, responseBytes.length);
            try (var os = exchange.getResponseBody()) {
                os.write(responseBytes);
            }
        }
    }
}
