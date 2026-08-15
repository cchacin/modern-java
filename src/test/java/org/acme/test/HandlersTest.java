package org.acme.test;

import java.io.PrintWriter;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.acme.model.Alert;
import org.acme.model.FaultType;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.web.ArchitectureModalHandler;
import org.acme.web.CsvExportHandler;
import org.acme.web.DemoScenarioHandler;
import org.acme.web.FaultInjectorHandler;
import org.acme.web.ModalCloseHandler;
import org.acme.web.SensorHistoryHandler;
import org.acme.web.SimulatorStartHandler;
import org.acme.web.SimulatorStopHandler;
import org.acme.web.SseHandler;
import org.acme.web.StaticFileHandler;
import org.acme.web.SystemResetHandler;
import org.acme.web.TelemetryIngestionHandler;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class HandlersTest implements WithAssertions {

    @Nested
    class SseHandlerTests {
        @Test
        void shouldRejectNonGetRequests() throws Exception {
            var clients = new ArrayList<PrintWriter>();
            var handler = new SseHandler(clients);
            var exchange = new FakeHttpExchange("POST", "/sse");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
            assertThat(clients).isEmpty();
        }

        @Test
        void shouldAcceptGetRequestAndRegisterClient() throws Exception {
            var clients = new ArrayList<PrintWriter>();
            var handler = new SseHandler(clients);
            var exchange = new FakeHttpExchange("GET", "/sse");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/event-stream");
            assertThat(exchange.getResponseHeaders().getFirst("Cache-Control"))
                    .isEqualTo("no-cache");
            assertThat(exchange.getResponseHeaders().getFirst("Connection"))
                    .isEqualTo("keep-alive");
            assertThat(clients).hasSize(1);
            assertThat(exchange.getResponseString())
                    .contains("event: ping")
                    .contains("data: connection established");
        }
    }

    @Nested
    class SimulatorStartHandlerTests {
        @Test
        void shouldRejectNonPostRequests() throws Exception {
            var started = new AtomicBoolean(false);
            var handler = new SimulatorStartHandler(() -> started.set(true));
            var exchange = new FakeHttpExchange("GET", "/simulator/start");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
            assertThat(started.get()).isFalse();
        }

        @Test
        void shouldRunStarterAndReturnHtmlBadge() throws Exception {
            var started = new AtomicBoolean(false);
            var handler = new SimulatorStartHandler(() -> started.set(true));
            var exchange = new FakeHttpExchange("POST", "/simulator/start");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(started.get()).isTrue();
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/html; charset=utf-8");
            assertThat(exchange.getResponseString())
                    .contains("btn-stop")
                    .contains("Connected & Active");
        }
    }

    @Nested
    class SimulatorStopHandlerTests {
        @Test
        void shouldRejectNonPostRequests() throws Exception {
            var stopped = new AtomicBoolean(false);
            var handler = new SimulatorStopHandler(() -> stopped.set(true));
            var exchange = new FakeHttpExchange("GET", "/simulator/stop");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
            assertThat(stopped.get()).isFalse();
        }

        @Test
        void shouldRunStopperAndReturnHtmlBadge() throws Exception {
            var stopped = new AtomicBoolean(false);
            var handler = new SimulatorStopHandler(() -> stopped.set(true));
            var exchange = new FakeHttpExchange("POST", "/simulator/stop");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(stopped.get()).isTrue();
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/html; charset=utf-8");
            assertThat(exchange.getResponseString())
                    .contains("btn-start")
                    .contains("Connected & Idle");
        }
    }

    @Nested
    class StaticFileHandlerTests {
        @Test
        void shouldRejectNonGetRequests() throws Exception {
            var handler =
                    new StaticFileHandler(
                            ArrayList::new,
                            id -> 0.0,
                            id -> 0.0,
                            (id, pts) -> new double[0],
                            ArrayList::new,
                            () -> false);
            var exchange = new FakeHttpExchange("POST", "/");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
        }

        @Test
        void shouldReturn404ForUnknownFile() throws Exception {
            var handler =
                    new StaticFileHandler(
                            ArrayList::new,
                            id -> 0.0,
                            id -> 0.0,
                            (id, pts) -> new double[0],
                            ArrayList::new,
                            () -> false);
            var exchange = new FakeHttpExchange("GET", "/does-not-exist.html");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(404);
        }

        @Test
        void shouldServeStaticCssFile() throws Exception {
            var handler =
                    new StaticFileHandler(
                            ArrayList::new,
                            id -> 0.0,
                            id -> 0.0,
                            (id, pts) -> new double[0],
                            ArrayList::new,
                            () -> false);
            var exchange = new FakeHttpExchange("GET", "/style.css");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/css; charset=utf-8");
        }

        @Test
        void shouldRenderIndexHtmlWithEmptyData() throws Exception {
            var handler =
                    new StaticFileHandler(
                            ArrayList::new,
                            id -> Double.NaN,
                            id -> Double.NaN,
                            (id, pts) -> new double[0],
                            ArrayList::new,
                            () -> false);
            var exchange = new FakeHttpExchange("GET", "/");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/html; charset=utf-8");

            var response = exchange.getResponseString();
            assertThat(response).contains("Connected & Idle");
            assertThat(response).contains("Waiting for data stream...");
            assertThat(response).contains("All systems nominal. No anomalies detected.");
        }

        @Test
        void shouldRenderIndexHtmlWithActiveDataAndTrendArrows() throws Exception {
            var readings =
                    List.of(
                            new SensorReading(
                                    "living-room-temp",
                                    SensorType.TEMPERATURE,
                                    22.5,
                                    Instant.now()),
                            new SensorReading(
                                    "kitchen-temp", SensorType.TEMPERATURE, 24.1, Instant.now()),
                            new SensorReading(
                                    "bathroom-humidity", SensorType.HUMIDITY, 55.0, Instant.now()),
                            new SensorReading(
                                    "main-power-meter",
                                    SensorType.POWER_CONSUMPTION,
                                    350.0,
                                    Instant.now()),
                            new SensorReading(
                                    "living-room-aqi",
                                    SensorType.AIR_QUALITY,
                                    42.0,
                                    Instant.now()));

            var alerts =
                    List.of(
                            new Alert(
                                    "living-room-temp",
                                    SensorType.TEMPERATURE,
                                    "Temp spike!",
                                    Instant.now()));

            var handler =
                    new StaticFileHandler(
                            () -> readings,
                            id -> {
                                if (id.equals("living-room-temp")) return 22.0;
                                if (id.equals("kitchen-temp")) return 24.0;
                                return 50.0;
                            },
                            id -> {
                                // Return higher prediction to trigger rising trend arrows
                                if (id.equals("living-room-temp"))
                                    return 25.0; // Temp rising (orange)
                                if (id.equals("kitchen-temp")) return 20.0; // Temp falling (blue)
                                if (id.equals("bathroom-humidity"))
                                    return 60.0; // Humidity rising (blue)
                                if (id.equals("main-power-meter"))
                                    return 400.0; // Power rising (yellow)
                                if (id.equals("living-room-aqi")) return 80.0; // AQI rising (red)
                                return 0.0;
                            },
                            (id, pts) -> new double[] {20.0, 21.0, 22.0},
                            () -> alerts,
                            () -> true);
            var exchange = new FakeHttpExchange("GET", "/index.html");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);

            var response = exchange.getResponseString();
            assertThat(response).contains("Connected & Active");
            // Values check
            assertThat(response).contains("22.5");
            assertThat(response).contains("24.1");
            assertThat(response).contains("55.0");
            assertThat(response).contains("350.0");
            assertThat(response).contains("42.0");

            // Averages check
            assertThat(response).contains("22.0");
            assertThat(response).contains("24.0");

            // Trend checks (rising/falling HTML elements)
            assertThat(response).contains("text-orange-500 animate-pulse"); // TEMPERATURE rising
            assertThat(response)
                    .contains("text-blue-500 animate-pulse"); // TEMPERATURE falling or HUMIDITY
            // rising
            assertThat(response).contains("text-yellow-500 animate-pulse"); // POWER rising
            assertThat(response).contains("text-red-500 animate-pulse"); // AQI rising

            // Alerts check
            assertThat(response).contains("Temp spike!");
            assertThat(response).doesNotContain("no-alerts-placeholder");
        }

        @Test
        void shouldRenderFallingTrendsCorrectly() throws Exception {
            var readings =
                    List.of(
                            new SensorReading(
                                    "bathroom-humidity", SensorType.HUMIDITY, 55.0, Instant.now()),
                            new SensorReading(
                                    "main-power-meter",
                                    SensorType.POWER_CONSUMPTION,
                                    350.0,
                                    Instant.now()),
                            new SensorReading(
                                    "living-room-aqi",
                                    SensorType.AIR_QUALITY,
                                    42.0,
                                    Instant.now()));

            var handler =
                    new StaticFileHandler(
                            () -> readings,
                            id -> 50.0,
                            id -> {
                                // Return lower prediction to trigger falling trend arrows
                                if (id.equals("bathroom-humidity"))
                                    return 40.0; // Humidity falling (emerald)
                                if (id.equals("main-power-meter"))
                                    return 200.0; // Power falling (gray)
                                if (id.equals("living-room-aqi"))
                                    return 20.0; // AQI falling (emerald)
                                return 0.0;
                            },
                            (id, pts) -> new double[] {20.0, 21.0, 22.0},
                            ArrayList::new,
                            () -> true);
            var exchange = new FakeHttpExchange("GET", "/index.html");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);

            var response = exchange.getResponseString();
            assertThat(response)
                    .contains("text-emerald-500 animate-pulse"); // HUMIDITY / AQI falling
            assertThat(response).contains("text-gray-500 animate-pulse"); // POWER falling
        }

        @Test
        void shouldHandleVariousContentTypesAndCloseMatches() throws Exception {
            var handler =
                    new StaticFileHandler(
                            () ->
                                    List.of(
                                            new SensorReading(
                                                    "living-room-temp",
                                                    SensorType.TEMPERATURE,
                                                    22.0,
                                                    Instant.now())),
                            id -> 0.0,
                            id -> 22.01, // Difference is 0.01 (< 0.05) -> should trigger trend
                            // arrow →
                            (id, pts) -> new double[0],
                            ArrayList::new,
                            () -> false);

            // Test close match prediction
            var exchangeIndex = new FakeHttpExchange("GET", "/");
            handler.handle(exchangeIndex);
            assertThat(exchangeIndex.getResponseString()).contains("text-gray-400\">→</span>");

            // Test HTML file extension from static route
            var exchangeHtml = new FakeHttpExchange("GET", "/alert_card.html");
            handler.handle(exchangeHtml);
            assertThat(exchangeHtml.getResponseCode()).isEqualTo(200);
            assertThat(exchangeHtml.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/html; charset=utf-8");

            // Test JS file extension
            var exchangeJs = new FakeHttpExchange("GET", "/vendor/htmx.min.js");
            handler.handle(exchangeJs);
            assertThat(exchangeJs.getResponseCode()).isEqualTo(200);
            assertThat(exchangeJs.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/javascript; charset=utf-8");

            // Test PNG file extension
            var exchangePng = new FakeHttpExchange("GET", "/favicon.png");
            handler.handle(exchangePng);
            assertThat(exchangePng.getResponseCode()).isEqualTo(200);
            assertThat(exchangePng.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("image/png");
        }
    }

    @Nested
    class FaultInjectorHandlerTests {
        @Test
        void shouldRejectNonPostRequests() throws Exception {
            var injected = new AtomicBoolean(false);
            var handler = new FaultInjectorHandler(type -> injected.set(true));
            var exchange = new FakeHttpExchange("GET", "/api/fault/inject?type=TEMP_SPIKE");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
            assertThat(injected.get()).isFalse();
        }

        @Test
        void shouldInjectFaultAndReturnHtmlResponse() throws Exception {
            var injectedType = new AtomicReference<FaultType>();
            var handler = new FaultInjectorHandler(injectedType::set);
            var exchange = new FakeHttpExchange("POST", "/api/fault/inject?type=TEMP_SPIKE");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(injectedType.get()).isEqualTo(FaultType.TEMP_SPIKE);
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/html; charset=utf-8");
            assertThat(exchange.getResponseString()).contains("Fault injected: TEMP_SPIKE");
        }
    }

    @Nested
    class TelemetryIngestionHandlerTests {

        @Test
        void shouldRejectNullConsumerInConstructor() {
            assertThatThrownBy(() -> new TelemetryIngestionHandler(null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        void shouldRejectNonPostRequests() throws Exception {
            var ingested = new AtomicReference<SensorReading>();
            var handler = new TelemetryIngestionHandler(ingested::set);
            var exchange = new FakeHttpExchange("GET", "/api/telemetry");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
            assertThat(ingested.get()).isNull();
        }

        @Test
        void shouldRejectEmptyOrMalformedPayloads() throws Exception {
            var ingested = new AtomicReference<SensorReading>();
            var handler = new TelemetryIngestionHandler(ingested::set);

            var exchangeEmpty = new FakeHttpExchange("POST", "/api/telemetry");
            handler.handle(exchangeEmpty);
            assertThat(exchangeEmpty.getResponseCode()).isEqualTo(400);

            var exchangeInvalidJson = new FakeHttpExchange("POST", "/api/telemetry");
            exchangeInvalidJson.setRequestBody("{\"sensorId\":\"\"}");
            handler.handle(exchangeInvalidJson);
            assertThat(exchangeInvalidJson.getResponseCode()).isEqualTo(400);

            assertThat(ingested.get()).isNull();
        }

        @Test
        void shouldRejectUnknownSensorType() throws Exception {
            var ingested = new AtomicReference<SensorReading>();
            var handler = new TelemetryIngestionHandler(ingested::set);

            var exchange = new FakeHttpExchange("POST", "/api/telemetry");
            exchange.setRequestBody(
                    "{\"sensorId\":\"esp32-1\",\"type\":\"UNKNOWN_TYPE\",\"value\":24.5}");
            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(400);
            assertThat(exchange.getResponseString()).contains("Unknown sensor type");
            assertThat(ingested.get()).isNull();
        }

        @Test
        void shouldAcceptValidJsonPayloadAndIngestReading() throws Exception {
            var ingested = new AtomicReference<SensorReading>();
            var handler = new TelemetryIngestionHandler(ingested::set);

            var exchange = new FakeHttpExchange("POST", "/api/telemetry");
            exchange.setRequestBody(
                    "{\"sensorId\":\"esp32-living-room\",\"type\":\"TEMPERATURE\",\"value\":24.5}");
            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(ingested.get()).isNotNull();
            assertThat(ingested.get().sensorId()).isEqualTo("esp32-living-room");
            assertThat(ingested.get().type()).isEqualTo(SensorType.TEMPERATURE);
            assertThat(ingested.get().value()).isEqualTo(24.5);
            assertThat(exchange.getResponseString()).contains("esp32-living-room");
        }

        @Test
        void shouldAcceptValidFormUrlEncodedPayload() throws Exception {
            var ingested = new AtomicReference<SensorReading>();
            var handler = new TelemetryIngestionHandler(ingested::set);

            var exchange = new FakeHttpExchange("POST", "/api/telemetry");
            exchange.setRequestBody("sensorId=shelly-power-1&type=POWER_CONSUMPTION&value=1450.0");
            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(ingested.get()).isNotNull();
            assertThat(ingested.get().sensorId()).isEqualTo("shelly-power-1");
            assertThat(ingested.get().type()).isEqualTo(SensorType.POWER_CONSUMPTION);
            assertThat(ingested.get().value()).isEqualTo(1450.0);
        }

        @Test
        void shouldReturnHtmlResponseWhenAcceptHeaderContainsHtml() throws Exception {
            var ingested = new AtomicReference<SensorReading>();
            var handler = new TelemetryIngestionHandler(ingested::set);

            var exchange = new FakeHttpExchange("POST", "/api/telemetry");
            exchange.getRequestHeaders().set("Accept", "text/html,application/xhtml+xml");
            exchange.setRequestBody(
                    "{\"sensorId\":\"esp32-living-room\",\"type\":\"TEMPERATURE\",\"value\":24.5}");
            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/html; charset=utf-8");
            assertThat(exchange.getResponseString()).contains("esp32-living-room");
        }

        @Test
        void shouldHandleFormUrlEncodedValidationErrors() throws Exception {
            var ingested = new AtomicReference<SensorReading>();
            var handler = new TelemetryIngestionHandler(ingested::set);

            // Invalid type
            var ex1 = new FakeHttpExchange("POST", "/api/telemetry");
            ex1.setRequestBody("sensorId=s1&type=BAD_TYPE&value=10.0");
            handler.handle(ex1);
            assertThat(ex1.getResponseCode()).isEqualTo(400);

            // Invalid number
            var ex2 = new FakeHttpExchange("POST", "/api/telemetry");
            ex2.setRequestBody("sensorId=s1&type=TEMPERATURE&value=not_a_number");
            handler.handle(ex2);
            assertThat(ex2.getResponseCode()).isEqualTo(400);

            // Missing sensorId
            var ex3 = new FakeHttpExchange("POST", "/api/telemetry");
            ex3.setRequestBody("type=TEMPERATURE&value=20.0");
            handler.handle(ex3);
            assertThat(ex3.getResponseCode()).isEqualTo(400);

            // Missing type
            var ex4 = new FakeHttpExchange("POST", "/api/telemetry");
            ex4.setRequestBody("sensorId=s1&value=20.0");
            handler.handle(ex4);
            assertThat(ex4.getResponseCode()).isEqualTo(400);

            // Missing value
            var ex5 = new FakeHttpExchange("POST", "/api/telemetry");
            ex5.setRequestBody("sensorId=s1&type=TEMPERATURE");
            handler.handle(ex5);
            assertThat(ex5.getResponseCode()).isEqualTo(400);

            assertThat(ingested.get()).isNull();
        }
    }

    @Nested
    class SensorHistoryHandlerTests {
        @Test
        void shouldRejectNonGetRequests() throws Exception {
            var handler = new SensorHistoryHandler((id, limit) -> List.of());
            var exchange = new FakeHttpExchange("POST", "/api/sensor/history");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
        }

        @Test
        void shouldRenderModalHtmlForSensorHistory() throws Exception {
            var reading = new SensorReading("temp-1", SensorType.TEMPERATURE, 25.5, Instant.now());
            var handler = new SensorHistoryHandler((id, limit) -> List.of(reading));
            var exchange = new FakeHttpExchange("GET", "/api/sensor/history?id=temp-1");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/html; charset=utf-8");
            var response = exchange.getResponseString();
            assertThat(response).contains("history-modal");
            assertThat(response).contains("temp-1");
            assertThat(response).contains("25.5");
        }
    }

    @Nested
    class ModalCloseHandlerTests {
        @Test
        void shouldRejectNonGetRequests() throws Exception {
            var handler = new ModalCloseHandler();
            var exchange = new FakeHttpExchange("POST", "/api/modal/close");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
        }

        @Test
        void shouldReturn200EmptyBodyForClose() throws Exception {
            var handler = new ModalCloseHandler();
            var exchange = new FakeHttpExchange("GET", "/api/modal/close");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseString()).isEmpty();
        }
    }

    @Nested
    class CsvExportHandlerTests {
        @Test
        void shouldRejectNonGetRequests() throws Exception {
            var handler = new CsvExportHandler((id, limit) -> List.of());
            var exchange = new FakeHttpExchange("POST", "/api/export/csv");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
        }

        @Test
        void shouldExportTelemetryHistoryAsCsv() throws Exception {
            var now = Instant.now();
            var reading = new SensorReading("temp-1", SensorType.TEMPERATURE, 25.5, now);
            var handler = new CsvExportHandler((id, limit) -> List.of(reading));
            var exchange = new FakeHttpExchange("GET", "/api/export/csv?id=temp-1");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/csv; charset=utf-8");
            assertThat(exchange.getResponseHeaders().getFirst("Content-Disposition"))
                    .contains("temp-1-telemetry.csv");
            var csv = exchange.getResponseString();
            assertThat(csv).contains("timestamp,sensor_id,type,value");
            assertThat(csv).contains("temp-1,TEMPERATURE,25.50");
        }
    }

    @Nested
    class DemoScenarioHandlerTests {
        @Test
        void shouldRejectNullArguments() {
            assertThatThrownBy(
                            () ->
                                    new DemoScenarioHandler(
                                            null,
                                            () -> {},
                                            type -> {},
                                            () -> {},
                                            (e, d) -> {},
                                            () -> "",
                                            0L,
                                            ms -> {}))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(
                            () ->
                                    new DemoScenarioHandler(
                                            () -> {},
                                            null,
                                            type -> {},
                                            () -> {},
                                            (e, d) -> {},
                                            () -> "",
                                            0L,
                                            ms -> {}))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(
                            () ->
                                    new DemoScenarioHandler(
                                            () -> {},
                                            () -> {},
                                            null,
                                            () -> {},
                                            (e, d) -> {},
                                            () -> "",
                                            0L,
                                            ms -> {}))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(
                            () ->
                                    new DemoScenarioHandler(
                                            () -> {},
                                            () -> {},
                                            type -> {},
                                            null,
                                            (e, d) -> {},
                                            () -> "",
                                            0L,
                                            ms -> {}))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(
                            () ->
                                    new DemoScenarioHandler(
                                            () -> {},
                                            () -> {},
                                            type -> {},
                                            () -> {},
                                            null,
                                            () -> "",
                                            0L,
                                            ms -> {}))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(
                            () ->
                                    new DemoScenarioHandler(
                                            () -> {},
                                            () -> {},
                                            type -> {},
                                            () -> {},
                                            (e, d) -> {},
                                            null,
                                            0L,
                                            ms -> {}))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(
                            () ->
                                    new DemoScenarioHandler(
                                            () -> {},
                                            () -> {},
                                            type -> {},
                                            () -> {},
                                            (e, d) -> {},
                                            () -> "",
                                            0L,
                                            null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        void shouldConstructWithSixArgsAndExecuteWithOneMsDelay() throws Exception {
            var started = new AtomicBoolean(false);
            var handler =
                    new DemoScenarioHandler(
                            () -> started.set(true),
                            () -> {},
                            type -> {},
                            () -> {},
                            (e, d) -> {},
                            () -> "<div id=\"controls-panel\"></div>",
                            1L,
                            Thread::sleep);
            assertThat(handler).isNotNull();

            var exchange = new FakeHttpExchange("POST", "/api/scenario/demo");
            handler.handle(exchange);
            assertThat(exchange.getResponseCode()).isEqualTo(200);

            Thread.sleep(50);
            assertThat(started.get()).isTrue();
        }

        @Test
        void shouldRejectNonPostRequests() throws Exception {
            var started = new AtomicBoolean(false);
            var handler =
                    new DemoScenarioHandler(
                            () -> started.set(true),
                            () -> {},
                            type -> {},
                            () -> {},
                            (e, d) -> {},
                            () -> "",
                            0L,
                            ms -> {});
            var exchange = new FakeHttpExchange("GET", "/api/scenario/demo");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
            assertThat(started.get()).isFalse();
        }

        @Test
        void shouldTriggerDemoScenarioAndReturnHtmlBadge() throws Exception {
            var started = new AtomicBoolean(false);
            var stopped = new AtomicBoolean(false);
            var cleared = new AtomicBoolean(false);
            var broadcasted = new AtomicBoolean(false);
            var injectedTypes = new ArrayList<FaultType>();
            var handler =
                    new DemoScenarioHandler(
                            () -> started.set(true),
                            () -> stopped.set(true),
                            injectedTypes::add,
                            () -> cleared.set(true),
                            (e, d) -> broadcasted.set(true),
                            () -> "<div id=\"controls-panel\"></div>",
                            0L,
                            ms -> {});
            var exchange = new FakeHttpExchange("POST", "/api/scenario/demo");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/html; charset=utf-8");
            assertThat(exchange.getResponseString()).contains("Auto-Demo Running");

            // Allow Virtual Thread background task to complete instant execution
            Thread.sleep(100);
            assertThat(started.get()).isTrue();
            assertThat(stopped.get()).isTrue();
            assertThat(injectedTypes)
                    .containsExactly(
                            FaultType.TEMP_SPIKE,
                            FaultType.FIRE_HAZARD,
                            FaultType.POOR_AQI,
                            FaultType.NONE);
            assertThat(cleared.get()).isTrue();
            assertThat(broadcasted.get()).isTrue();
        }

        @Test
        void shouldHandleInterruptedExceptionInVirtualThread() throws Exception {
            var handler =
                    new DemoScenarioHandler(
                            () -> {},
                            () -> {},
                            type -> {},
                            () -> {},
                            (e, d) -> {},
                            () -> "",
                            0L,
                            ms -> {
                                throw new InterruptedException("Simulated interrupt");
                            });
            var exchange = new FakeHttpExchange("POST", "/api/scenario/demo");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            Thread.sleep(100);
        }
    }

    @Nested
    class SystemResetHandlerTests {
        @Test
        void shouldRejectNullArguments() {
            assertThatThrownBy(() -> new SystemResetHandler(null, () -> {}))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> new SystemResetHandler(type -> {}, null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        void shouldRejectNonPostRequests() throws Exception {
            var handler = new SystemResetHandler(type -> {}, () -> {});
            var exchange = new FakeHttpExchange("GET", "/api/scenario/reset");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
        }

        @Test
        void shouldResetFaultsClearAlertsAndReturnHtml() throws Exception {
            var faultInjected = new AtomicReference<FaultType>();
            var cleared = new AtomicBoolean(false);
            var handler = new SystemResetHandler(faultInjected::set, () -> cleared.set(true));
            var exchange = new FakeHttpExchange("POST", "/api/scenario/reset");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(faultInjected.get()).isEqualTo(FaultType.NONE);
            assertThat(cleared.get()).isTrue();
            assertThat(exchange.getResponseString()).contains("System Reset Complete");
        }
    }

    @Nested
    class ArchitectureModalHandlerTests {
        @Test
        void shouldRejectNonGetRequests() throws Exception {
            var handler = new ArchitectureModalHandler();
            var exchange = new FakeHttpExchange("POST", "/api/architecture");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(405);
        }

        @Test
        void shouldRenderArchitectureModalHtml() throws Exception {
            var handler = new ArchitectureModalHandler();
            var exchange = new FakeHttpExchange("GET", "/api/architecture");

            handler.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseHeaders().getFirst("Content-Type"))
                    .isEqualTo("text/html; charset=utf-8");
            var html = exchange.getResponseString();
            assertThat(html).contains("JDK 26 Architecture Pipeline");
            assertThat(html).contains("Virtual Threads");
            assertThat(html).contains("Stream Gatherers");
            assertThat(html).contains("Vector API");
        }
    }
}
