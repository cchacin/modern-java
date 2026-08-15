package org.acme.web;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.System.Logger.Level;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.acme.model.Alert;
import org.acme.model.FaultType;
import org.acme.model.Result;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.util.TraceLogger;

public final class HubServer {

    private static final TraceLogger LOGGER = TraceLogger.getLogger(HubServer.class);

    private final int port;
    private final Supplier<List<SensorReading>> recentReadingsSupplier;
    private final Function<String, Double> movingAverageCalculator;
    private final Function<String, Double> predictionCalculator;
    private final BiFunction<String, Integer, double[]> recentHistorySupplier;
    private final Supplier<List<Alert>> activeAlertsSupplier;
    private final BooleanSupplier simulatorRunningChecker;
    private final Runnable simulatorStarter;
    private final Runnable simulatorStopper;
    private final Consumer<FaultType> faultInjector;
    private final Consumer<SensorReading> telemetryIngestor;
    private final Runnable alertsClearer;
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
            Supplier<List<Alert>> activeAlertsSupplier) {
        this(
                port,
                recentReadingsSupplier,
                movingAverageCalculator,
                predictionCalculator,
                recentHistorySupplier,
                activeAlertsSupplier,
                () -> false,
                () -> {},
                () -> {},
                fault -> {},
                reading -> {});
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
        this(
                port,
                recentReadingsSupplier,
                movingAverageCalculator,
                predictionCalculator,
                recentHistorySupplier,
                activeAlertsSupplier,
                simulatorRunningChecker,
                simulatorStarter,
                simulatorStopper,
                fault -> {},
                reading -> {});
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
            Runnable simulatorStopper,
            Consumer<FaultType> faultInjector) {
        this(
                port,
                recentReadingsSupplier,
                movingAverageCalculator,
                predictionCalculator,
                recentHistorySupplier,
                activeAlertsSupplier,
                simulatorRunningChecker,
                simulatorStarter,
                simulatorStopper,
                faultInjector,
                reading -> {});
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
            Runnable simulatorStopper,
            Consumer<FaultType> faultInjector,
            Consumer<SensorReading> telemetryIngestor) {
        this(
                port,
                recentReadingsSupplier,
                movingAverageCalculator,
                predictionCalculator,
                recentHistorySupplier,
                activeAlertsSupplier,
                simulatorRunningChecker,
                simulatorStarter,
                simulatorStopper,
                faultInjector,
                telemetryIngestor,
                () -> {});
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
            Runnable simulatorStopper,
            Consumer<FaultType> faultInjector,
            Consumer<SensorReading> telemetryIngestor,
            Runnable alertsClearer) {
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
        this.faultInjector = Objects.requireNonNull(faultInjector, "faultInjector cannot be null");
        this.telemetryIngestor =
                Objects.requireNonNull(telemetryIngestor, "telemetryIngestor cannot be null");
        this.alertsClearer = Objects.requireNonNull(alertsClearer, "alertsClearer cannot be null");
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
                new TracingHttpHandlerDecorator(
                        new StaticFileHandler(
                                recentReadingsSupplier,
                                movingAverageCalculator,
                                predictionCalculator,
                                recentHistorySupplier,
                                activeAlertsSupplier,
                                simulatorRunningChecker)));
        server.createContext(
                "/api/stream", new TracingHttpHandlerDecorator(new SseHandler(sseClients)));
        server.createContext(
                "/api/simulator/start",
                new TracingHttpHandlerDecorator(new SimulatorStartHandler(simulatorStarter)));
        server.createContext(
                "/api/simulator/stop",
                new TracingHttpHandlerDecorator(new SimulatorStopHandler(simulatorStopper)));
        server.createContext(
                "/api/fault/inject",
                new TracingHttpHandlerDecorator(new FaultInjectorHandler(faultInjector)));
        server.createContext(
                "/api/telemetry",
                new TracingHttpHandlerDecorator(new TelemetryIngestionHandler(telemetryIngestor)));
        server.createContext(
                "/api/sensor/history",
                new TracingHttpHandlerDecorator(
                        new SensorHistoryHandler(
                                (id, limit) ->
                                        recentReadingsSupplier.get().stream()
                                                .filter(r -> id.equals(r.sensorId()))
                                                .toList())));
        server.createContext(
                "/api/modal/close", new TracingHttpHandlerDecorator(new ModalCloseHandler()));
        server.createContext(
                "/api/export/csv",
                new TracingHttpHandlerDecorator(
                        new CsvExportHandler(
                                (id, limit) ->
                                        recentReadingsSupplier.get().stream()
                                                .filter(r -> id.equals(r.sensorId()))
                                                .toList())));
        server.createContext(
                "/api/scenario/demo",
                new TracingHttpHandlerDecorator(
                        new DemoScenarioHandler(
                                simulatorStarter,
                                simulatorStopper,
                                faultInjector,
                                alertsClearer,
                                this::broadcastSseEvent,
                                () -> renderControlsPanel(false))));
        server.createContext(
                "/api/scenario/reset",
                new TracingHttpHandlerDecorator(
                        new SystemResetHandler(faultInjector, alertsClearer)));
        server.createContext(
                "/api/architecture",
                new TracingHttpHandlerDecorator(new ArchitectureModalHandler()));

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

    void broadcastSseEvent(String eventName, String data) {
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

    static String renderStatusBadge(boolean active) {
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

    static String renderControlsPanel(boolean active) {
        var startBtn =
                active
                        ? """
                        <button id="btn-start" class="btn" style="background: rgba(255,255,255,0.05); color: var(--text-sub); cursor: not-allowed;" disabled>Start Simulator</button>
                        """
                                .stripIndent()
                                .trim()
                        : """
                        <button id="btn-start" class="btn btn-primary" hx-post="/api/simulator/start" hx-target="#controls-panel" hx-swap="outerHTML">Start Simulator</button>
                        """
                                .stripIndent()
                                .trim();
        var stopBtn =
                active
                        ? """
                        <button id="btn-stop" class="btn btn-danger" hx-post="/api/simulator/stop" hx-target="#controls-panel" hx-swap="outerHTML">Stop Simulator</button>
                        """
                                .stripIndent()
                                .trim()
                        : """
                        <button id="btn-stop" class="btn" style="background: rgba(239,68,68,0.05); color: rgba(239,68,68,0.4); cursor: not-allowed;" disabled>Stop Simulator</button>
                        """
                                .stripIndent()
                                .trim();
        return CONTROLS_PANEL_TEMPLATE
                .get()
                .replace("${start_button}", startBtn)
                .replace("${stop_button}", stopBtn)
                .trim();
    }

    static String renderReadingRow(SensorReading r, boolean isAnomalous) {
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

    static String renderAlertCard(Alert a) {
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

    static String renderTrendArrow(SensorReading r, double predicted) {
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

    static String getSparklineColor(SensorType type) {
        return switch (type) {
            case TEMPERATURE -> "#f97316";
            case HUMIDITY -> "#3b82f6";
            case POWER_CONSUMPTION -> "#eab308";
            case AIR_QUALITY -> "#10b981";
        };
    }
}
