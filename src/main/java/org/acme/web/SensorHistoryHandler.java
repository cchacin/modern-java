package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import org.acme.analysis.*;
import org.acme.model.*;

public final class SensorHistoryHandler implements HttpHandler {

    private final BiFunction<String, Integer, List<SensorReading>> historySupplier;

    public SensorHistoryHandler(BiFunction<String, Integer, List<SensorReading>> historySupplier) {
        this.historySupplier =
                Objects.requireNonNull(historySupplier, "historySupplier cannot be null");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        var query = exchange.getRequestURI().getQuery();
        var sensorId = "living-room-temp"; // Default fallback
        if (query != null && query.contains("id=")) {
            for (var param : query.split("&")) {
                var pair = param.split("=");
                if (pair.length == 2 && "id".equalsIgnoreCase(pair[0])) {
                    sensorId = pair[1];
                    break;
                }
            }
        }

        var readings = historySupplier.apply(sensorId, 50);
        var strokeColor = getStrokeColor(sensorId);
        var chartSvg = SvgHistoricalChart.generate(readings, strokeColor);

        var min = readings.stream().mapToDouble(SensorReading::value).min().orElse(0.0);
        var max = readings.stream().mapToDouble(SensorReading::value).max().orElse(0.0);
        var avg = readings.stream().mapToDouble(SensorReading::value).average().orElse(0.0);

        var variance =
                readings.stream()
                        .mapToDouble(r -> Math.pow(r.value() - avg, 2))
                        .average()
                        .orElse(0.0);
        var stdDev = Math.sqrt(variance);

        var unit = getUnit(sensorId);

        var modalHtml =
                """
                <link rel="stylesheet" href="/main.css">
                <div class="modal-overlay" id="history-modal" role="dialog" aria-modal="true" aria-labelledby="history-modal-title">
                    <div class="modal-card">

                        <!-- Header -->
                        <div style="display: flex; align-items: center; justify-content: space-between; padding-bottom: 1rem; border-bottom: 1px solid var(--border-card); margin-bottom: 1.5rem;">
                            <div style="display: flex; align-items: center; gap: 0.75rem;">
                                <div style="width: 42px; height: 42px; border-radius: 12px; background: rgba(99, 102, 241, 0.15); border: 1px solid rgba(99, 102, 241, 0.3); display: flex; align-items: center; justify-content: center; font-size: 1.25rem;" aria-hidden="true">
                                    📊
                                </div>
                                <div>
                                    <h3 id="history-modal-title" style="font-size: 1.15rem; font-weight: 700; color: #ffffff; font-family: var(--font-mono); margin: 0;">%s</h3>
                                    <p style="font-size: 0.75rem; color: var(--text-sub); font-family: var(--font-mono); margin: 0;">1-Hour Telemetry & Volatility Analysis</p>
                                </div>
                            </div>
                            <button hx-get="/api/modal/close" hx-target="#modal-container" hx-swap="innerHTML" class="modal-close-icon" title="Close Modal (Esc)" aria-label="Close historical trends modal dialog">
                                ✕
                            </button>
                        </div>

                        <!-- 4-Stat Cards Grid -->
                        <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 1rem; margin-bottom: 1.5rem;">
                            <div class="card" style="padding: 1rem; font-family: var(--font-mono);">
                                <p style="font-size: 0.75rem; color: var(--text-sub); margin: 0 0 0.25rem 0;">Minimum</p>
                                <p style="font-size: 1.25rem; font-weight: 800; color: var(--emerald); margin: 0;">%.1f%s</p>
                            </div>
                            <div class="card" style="padding: 1rem; font-family: var(--font-mono);">
                                <p style="font-size: 0.75rem; color: var(--text-sub); margin: 0 0 0.25rem 0;">Maximum</p>
                                <p style="font-size: 1.25rem; font-weight: 800; color: var(--red); margin: 0;">%.1f%s</p>
                            </div>
                            <div class="card" style="padding: 1rem; font-family: var(--font-mono);">
                                <p style="font-size: 0.75rem; color: var(--text-sub); margin: 0 0 0.25rem 0;">Moving Average</p>
                                <p style="font-size: 1.25rem; font-weight: 800; color: var(--indigo); margin: 0;">%.1f%s</p>
                            </div>
                            <div class="card" style="padding: 1rem; font-family: var(--font-mono);">
                                <p style="font-size: 0.75rem; color: var(--text-sub); margin: 0 0 0.25rem 0;">Std Deviation</p>
                                <p style="font-size: 1.25rem; font-weight: 800; color: var(--amber); margin: 0;">±%.2f</p>
                            </div>
                        </div>

                        <!-- Expanded SVG Chart -->
                        <div class="card" style="padding: 1rem; margin-bottom: 1.5rem;">
                            %s
                        </div>

                        <!-- Footer Actions -->
                        <div style="display: flex; align-items: center; justify-content: space-between; padding-top: 1rem; border-top: 1px solid var(--border-card);">
                            <a href="/api/export/csv?id=%s" download="%s-telemetry.csv" class="btn btn-primary">
                                📥 Export CSV Data
                            </a>
                            <button hx-get="/api/modal/close" hx-target="#modal-container" hx-swap="innerHTML" class="btn btn-secondary">
                                Close Inspector
                            </button>
                        </div>

                    </div>
                </div>
                """
                        .formatted(
                                sensorId, min, unit, max, unit, avg, unit, stdDev, chartSvg,
                                sensorId, sensorId);

        var bytes = modalHtml.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String getStrokeColor(String sensorId) {
        return switch (sensorId) {
            case "kitchen-temp" -> "#f43f5e";
            case "bathroom-humidity" -> "#06b6d4";
            case "main-power-meter" -> "#eab308";
            case "living-room-aqi" -> "#a855f7";
            default -> "#6366f1";
        };
    }

    private static String getUnit(String sensorId) {
        return switch (sensorId) {
            case "living-room-temp", "kitchen-temp" -> "°C";
            case "bathroom-humidity" -> "%";
            case "main-power-meter" -> "W";
            case "living-room-aqi" -> "";
            default -> "";
        };
    }
}
