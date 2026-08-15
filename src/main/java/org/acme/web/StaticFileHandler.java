package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.acme.model.Alert;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;

public class StaticFileHandler implements HttpHandler {

    private static final LazyConstant<String> INDEX_HTML_TEMPLATE =
            LazyConstant.of(() -> loadResourceAsString("/web/index.html"));
    private static final LazyConstant<byte[]> HTMX_JS =
            LazyConstant.of(() -> loadResourceAsBytes("/web/vendor/htmx.min.js"));
    private static final LazyConstant<byte[]> SSE_JS =
            LazyConstant.of(() -> loadResourceAsBytes("/web/vendor/sse.js"));
    private static final LazyConstant<byte[]> STYLE_CSS =
            LazyConstant.of(() -> loadResourceAsBytes("/web/style.css"));
    private static final LazyConstant<byte[]> MAIN_CSS =
            LazyConstant.of(() -> loadResourceAsBytes("/web/main.css"));
    private static final LazyConstant<byte[]> FAVICON_PNG =
            LazyConstant.of(() -> loadResourceAsBytes("/web/favicon.png"));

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
                Objects.requireNonNull(predictionCalculator, "predictionCalculator cannot be null");
        this.recentHistorySupplier =
                Objects.requireNonNull(
                        recentHistorySupplier, "recentHistorySupplier cannot be null");
        this.activeAlertsSupplier =
                Objects.requireNonNull(activeAlertsSupplier, "activeAlertsSupplier cannot be null");
        this.simulatorRunningChecker =
                Objects.requireNonNull(
                        simulatorRunningChecker, "simulatorRunningChecker cannot be null");
    }

    private static String loadResourceAsString(String path) {
        try (var is = HubServer.class.getResourceAsStream(path)) {
            if (is == null) {
                throw new RuntimeException("Static resource not found: " + path);
            }
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed to load resource: " + path, e);
        }
    }

    private static byte[] loadResourceAsBytes(String path) {
        try (var is = HubServer.class.getResourceAsStream(path)) {
            if (is == null) {
                return new byte[0];
            }
            return is.readAllBytes();
        } catch (IOException e) {
            return new byte[0];
        }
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

        // For dynamic rendering of index.html using LazyConstant template
        if (path.equals("/index.html")) {
            var rawHtml = INDEX_HTML_TEMPLATE.get();
            if (rawHtml == null) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            // Render current state dynamically
            var active = simulatorRunningChecker.getAsBoolean();
            var renderedHtml =
                    rawHtml.replace("${status_badge}", HubServer.renderStatusBadge(active))
                            .replace("${controls_panel}", HubServer.renderControlsPanel(active))
                            .replace("${val_living_room_temp}", formatVal("living-room-temp"))
                            .replace("${avg_living_room_temp}", formatAvg("living-room-temp"))
                            .replace("${pred_living_room_temp}", formatPred("living-room-temp"))
                            .replace("${trend_living_room_temp}", formatTrend("living-room-temp"))
                            .replace(
                                    "${sparkline_living_room_temp}",
                                    formatSparkline("living-room-temp", SensorType.TEMPERATURE))
                            .replace("${val_kitchen_temp}", formatVal("kitchen-temp"))
                            .replace("${avg_kitchen_temp}", formatAvg("kitchen-temp"))
                            .replace("${pred_kitchen_temp}", formatPred("kitchen-temp"))
                            .replace("${trend_kitchen_temp}", formatTrend("kitchen-temp"))
                            .replace(
                                    "${sparkline_kitchen_temp}",
                                    formatSparkline("kitchen-temp", SensorType.TEMPERATURE))
                            .replace("${val_bathroom_humidity}", formatVal("bathroom-humidity"))
                            .replace("${avg_bathroom_humidity}", formatAvg("bathroom-humidity"))
                            .replace("${pred_bathroom_humidity}", formatPred("bathroom-humidity"))
                            .replace("${trend_bathroom_humidity}", formatTrend("bathroom-humidity"))
                            .replace(
                                    "${sparkline_bathroom_humidity}",
                                    formatSparkline("bathroom-humidity", SensorType.HUMIDITY))
                            .replace("${val_main_power_meter}", formatVal("main-power-meter"))
                            .replace("${avg_main_power_meter}", formatAvg("main-power-meter"))
                            .replace("${pred_main_power_meter}", formatPred("main-power-meter"))
                            .replace("${trend_main_power_meter}", formatTrend("main-power-meter"))
                            .replace(
                                    "${sparkline_main_power_meter}",
                                    formatSparkline(
                                            "main-power-meter", SensorType.POWER_CONSUMPTION))
                            .replace("${val_living_room_aqi}", formatVal("living-room-aqi"))
                            .replace("${avg_living_room_aqi}", formatAvg("living-room-aqi"))
                            .replace("${pred_living_room_aqi}", formatPred("living-room-aqi"))
                            .replace("${trend_living_room_aqi}", formatTrend("living-room-aqi"))
                            .replace(
                                    "${sparkline_living_room_aqi}",
                                    formatSparkline("living-room-aqi", SensorType.AIR_QUALITY))
                            .replace("${log_table_body}", renderLogTableBody())
                            .replace("${alerts_list}", renderAlertsList());

            var bytes = renderedHtml.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } else {
            // Serve cached static assets via LazyConstant
            var bytes =
                    switch (path) {
                        case "/style.css" -> STYLE_CSS.get();
                        case "/main.css" -> MAIN_CSS.get();
                        case "/vendor/htmx.min.js" -> HTMX_JS.get();
                        case "/vendor/sse.js" -> SSE_JS.get();
                        case "/favicon.png" -> FAVICON_PNG.get();
                        default -> loadResourceAsBytes("/web" + path);
                    };

            if (bytes == null || bytes.length == 0) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            var contentType =
                    switch (path) {
                        case String p when p.endsWith(".html") -> "text/html; charset=utf-8";
                        case String p when p.endsWith(".css") -> "text/css; charset=utf-8";
                        case String p when p.endsWith(".js") -> "text/javascript; charset=utf-8";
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
        return HubServer.renderTrendArrow(latest, pred);
    }

    private String formatSparkline(String sensorId, SensorType type) {
        var historyPoints = recentHistorySupplier.apply(sensorId, 15);
        return SvgSparkline.generate(historyPoints, HubServer.getSparklineColor(type));
    }

    private String renderLogTableBody() {
        var readings = recentReadingsSupplier.get();
        if (readings.isEmpty()) {
            return "<tr><td colspan=\"4\" class=\"text-center text-gray-500 py-6\">Waiting for data stream...</td></tr>";
        }
        // Reverse list to display newest first
        return readings.stream()
                .map(r -> HubServer.renderReadingRow(r, false))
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
