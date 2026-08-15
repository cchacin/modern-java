package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.lang.System.Logger.Level;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.acme.model.Result;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.util.TraceLogger;

public final class TelemetryIngestionHandler implements HttpHandler {

    private static final TraceLogger LOGGER =
            TraceLogger.getLogger(TelemetryIngestionHandler.class);
    private final Consumer<SensorReading> telemetryIngestor;

    public TelemetryIngestionHandler(Consumer<SensorReading> telemetryIngestor) {
        this.telemetryIngestor =
                Objects.requireNonNull(telemetryIngestor, "telemetryIngestor cannot be null");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            var response =
                    """
                    {
                        "status":"error",
                        "message":"Method Not Allowed. Use POST."
                    }
                    """
                            .stripIndent()
                            .trim();
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            var bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(405, bytes.length);
            try (var os = exchange.getResponseBody()) {
                os.write(bytes);
            }
            return;
        }

        var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        var parseResult = parseReadingResult(body);

        switch (parseResult) {
            case Result.Success<SensorReading, String>(var reading) -> {
                telemetryIngestor.accept(reading);

                LOGGER.log(
                        Level.INFO,
                        "Received real device telemetry from {0}: {1} = {2}",
                        reading.sensorId(),
                        reading.type(),
                        reading.value());

                String response;
                var acceptHeader = exchange.getRequestHeaders().getFirst("Accept");
                if (acceptHeader != null && acceptHeader.contains("text/html")) {
                    response =
                            """
                            <span class="inline-flex items-center rounded-md bg-emerald-50 px-2 py-1 text-xs font-medium text-emerald-700 ring-1 ring-inset ring-emerald-600/20">📱 Telemetry Received: %s (%.2f)</span>
                            """
                                    .stripIndent()
                                    .trim()
                                    .formatted(reading.sensorId(), reading.value());
                    exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
                } else {
                    response =
                            """
                            {"status":"ok","sensorId":"%s","type":"%s","value":%.2f}
                            """
                                    .stripIndent()
                                    .trim()
                                    .formatted(reading.sensorId(), reading.type(), reading.value());
                    exchange.getResponseHeaders()
                            .set("Content-Type", "application/json; charset=utf-8");
                }

                var bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                try (var os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
            case Result.Failure<SensorReading, String>(var errorMsg) -> {
                LOGGER.log(Level.WARNING, "Invalid device telemetry payload: {0}", errorMsg);
                var response =
                        """
                        {"status":"error","message":"%s"}
                        """
                                .stripIndent()
                                .trim()
                                .formatted(errorMsg);
                var bytes = response.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders()
                        .set("Content-Type", "application/json; charset=utf-8");
                exchange.sendResponseHeaders(400, bytes.length);
                try (var os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
        }
    }

    public static Result<SensorReading, String> parseReadingResult(String body) {
        if (body == null || body.isBlank()) {
            return Result.failure("Request body cannot be empty");
        }

        String sensorId = null;
        SensorType type = null;
        Double value = null;

        if (body.trim().startsWith("{")) {
            sensorId = extractJsonString(body, "sensorId");
            var typeStr = extractJsonString(body, "type");
            if (typeStr != null) {
                try {
                    type = SensorType.valueOf(typeStr.toUpperCase());
                } catch (IllegalArgumentException e) {
                    return Result.failure("Unknown sensor type: " + typeStr);
                }
            }
            var valStr = extractJsonNumber(body, "value");
            if (valStr != null) {
                try {
                    value = Double.parseDouble(valStr);
                } catch (NumberFormatException e) {
                    return Result.failure("Invalid numeric value: " + valStr);
                }
            }
        } else {
            for (var pair : body.split("&")) {
                var kv = pair.split("=");
                if (kv.length == 2) {
                    var key = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
                    var val = URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
                    if ("sensorId".equalsIgnoreCase(key)) {
                        sensorId = val;
                    } else if ("type".equalsIgnoreCase(key)) {
                        try {
                            type = SensorType.valueOf(val.toUpperCase());
                        } catch (IllegalArgumentException e) {
                            return Result.failure("Unknown sensor type: " + val);
                        }
                    } else if ("value".equalsIgnoreCase(key)) {
                        try {
                            value = Double.parseDouble(val);
                        } catch (NumberFormatException e) {
                            return Result.failure("Invalid numeric value: " + val);
                        }
                    }
                }
            }
        }

        if (sensorId == null || sensorId.isBlank()) {
            return Result.failure("Missing or invalid 'sensorId'");
        }
        if (type == null) {
            return Result.failure(
                    "Missing or invalid 'type' (expected: TEMPERATURE, POWER_CONSUMPTION, AIR_QUALITY, HUMIDITY)");
        }
        if (value == null) {
            return Result.failure("Missing or invalid 'value'");
        }

        return Result.success(new SensorReading(sensorId, type, value, Instant.now()));
    }

    private static String extractJsonString(String json, String key) {
        var pattern = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"([^\"]+)\"");
        var matcher = pattern.matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static String extractJsonNumber(String json, String key) {
        var pattern =
                Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)");
        var matcher = pattern.matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }
}
