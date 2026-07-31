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
                <div class="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-md transition-all" id="history-modal" style="position: fixed; top: 0; left: 0; right: 0; bottom: 0; z-index: 9999; display: flex; align-items: center; justify-content: center; background-color: rgba(2, 6, 23, 0.85); backdrop-filter: blur(12px); -webkit-backdrop-filter: blur(12px); padding: 1rem;">
                    <div class="relative w-full max-w-4xl glass-card rounded-2xl border border-white/10 p-6 shadow-[0_0_50px_rgba(0,0,0,0.8)] overflow-hidden" style="position: relative; width: 100%%; max-width: 56rem; max-height: 90vh; overflow-y: auto;">

                        <!-- Header -->
                        <div class="flex items-center justify-between pb-4 border-b border-white/10 mb-6">
                            <div class="flex items-center gap-3">
                                <div class="w-10 h-10 rounded-xl bg-indigo-500/10 border border-indigo-500/30 flex items-center justify-center text-xl">
                                    📊
                                </div>
                                <div>
                                    <h3 class="text-lg font-bold text-white tracking-tight font-mono">%s</h3>
                                    <p class="text-xs text-slate-400 font-mono">1-Hour Telemetry & Volatility Analysis</p>
                                </div>
                            </div>
                            <button hx-get="/api/modal/close" hx-target="#modal-container" hx-swap="innerHTML" class="w-8 h-8 rounded-lg bg-white/5 hover:bg-white/10 text-slate-400 hover:text-white flex items-center justify-center font-bold text-sm transition-all">
                                ✕
                            </button>
                        </div>

                        <!-- 4-Stat Cards -->
                        <div class="grid grid-cols-2 sm:grid-cols-4 gap-4 mb-6">
                            <div class="p-3.5 rounded-xl bg-slate-900/50 border border-white/5 font-mono">
                                <p class="text-xs text-slate-400">Minimum</p>
                                <p class="text-lg font-bold text-emerald-400">%.1f%s</p>
                            </div>
                            <div class="p-3.5 rounded-xl bg-slate-900/50 border border-white/5 font-mono">
                                <p class="text-xs text-slate-400">Maximum</p>
                                <p class="text-lg font-bold text-rose-400">%.1f%s</p>
                            </div>
                            <div class="p-3.5 rounded-xl bg-slate-900/50 border border-white/5 font-mono">
                                <p class="text-xs text-slate-400">Moving Average</p>
                                <p class="text-lg font-bold text-indigo-300">%.1f%s</p>
                            </div>
                            <div class="p-3.5 rounded-xl bg-slate-900/50 border border-white/5 font-mono">
                                <p class="text-xs text-slate-400">Std Deviation</p>
                                <p class="text-lg font-bold text-amber-400">±%.2f</p>
                            </div>
                        </div>

                        <!-- Expanded SVG Chart -->
                        <div class="p-4 rounded-xl bg-slate-950/60 border border-white/5 mb-6">
                            %s
                        </div>

                        <!-- Footer Actions -->
                        <div class="flex items-center justify-between pt-4 border-t border-white/10">
                            <a href="/api/export/csv?id=%s" download="%s-telemetry.csv" class="px-4 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-500 text-white font-medium text-xs font-mono transition-all flex items-center gap-2 shadow-[0_0_15px_rgba(99,102,241,0.4)]">
                                📥 Export CSV
                            </a>
                            <button hx-get="/api/modal/close" hx-target="#modal-container" hx-swap="innerHTML" class="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 text-xs font-mono font-medium transition-all">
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
