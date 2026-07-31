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

public final class CsvExportHandler implements HttpHandler {

    private final BiFunction<String, Integer, List<SensorReading>> historySupplier;

    public CsvExportHandler(BiFunction<String, Integer, List<SensorReading>> historySupplier) {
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
        var sensorId = "living-room-temp";
        if (query != null && query.contains("id=")) {
            for (var param : query.split("&")) {
                var pair = param.split("=");
                if (pair.length == 2 && "id".equalsIgnoreCase(pair[0])) {
                    sensorId = pair[1];
                    break;
                }
            }
        }

        var readings = historySupplier.apply(sensorId, 100);
        var sb = new StringBuilder();
        sb.append("timestamp,sensor_id,type,value\n");

        for (var r : readings) {
            sb.append(
                    """
                    %s,%s,%s,%.2f
                    """
                            .formatted(
                                    r.timestamp().toString(),
                                    r.sensorId(),
                                    r.type().name(),
                                    r.value()));
        }

        var csvBytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/csv; charset=utf-8");
        exchange.getResponseHeaders()
                .set(
                        "Content-Disposition",
                        "attachment; filename=\"" + sensorId + "-telemetry.csv\"");
        exchange.sendResponseHeaders(200, csvBytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(csvBytes);
        }
    }
}
