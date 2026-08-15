package org.acme.test;

import java.io.IOException;
import java.lang.System.Logger;
import java.util.concurrent.StructuredTaskScope;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import org.acme.util.TraceContext;
import org.acme.util.TraceLogger;
import org.acme.web.ModalCloseHandler;
import org.acme.web.TracingHttpHandlerDecorator;
import org.assertj.core.api.WithAssertions;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ScopedValueTracingTest implements WithAssertions {

    @Nested
    class TraceContextTests {

        @Test
        void shouldReturnFallbackWhenUnbound() {
            assertThat(TraceContext.currentTraceId()).isEqualTo("no-trace-id");
            assertThat(TraceContext.formatLogMessage("Hello"))
                    .isEqualTo("[traceId=no-trace-id] Hello");
            assertThat(TraceContext.formatLogMessage(null)).isEqualTo("[traceId=no-trace-id] ");
        }

        @Test
        void shouldBindAndUnbindTraceIdUsingRunWithTrace() {
            var capturedInside = new AtomicReference<String>();

            TraceContext.runWithTrace(
                    "req-test-123",
                    () -> {
                        capturedInside.set(TraceContext.currentTraceId());
                    });

            assertThat(capturedInside.get()).isEqualTo("req-test-123");
            assertThat(TraceContext.currentTraceId()).isEqualTo("no-trace-id");
        }

        @Test
        void shouldGenerateRandomTraceIdWhenNullOrBlankProvided() {
            var capturedInside = new AtomicReference<String>();

            TraceContext.runWithTrace(
                    null,
                    () -> {
                        capturedInside.set(TraceContext.currentTraceId());
                    });

            assertThat(capturedInside.get()).startsWith("req-");

            TraceContext.runWithTrace(
                    "   ",
                    () -> {
                        capturedInside.set(TraceContext.currentTraceId());
                    });

            assertThat(capturedInside.get()).startsWith("req-");
        }

        @Test
        void shouldExecuteCallWithTraceAndReturnResult() {
            var result =
                    TraceContext.callWithTrace(
                            "req-eval-999",
                            () -> {
                                assertThat(TraceContext.currentTraceId()).isEqualTo("req-eval-999");
                                return "success-value";
                            });

            assertThat(result).isEqualTo("success-value");
            assertThat(TraceContext.currentTraceId()).isEqualTo("no-trace-id");
        }

        @Test
        void shouldEnforceNullChecks() {
            assertThatThrownBy(() -> TraceContext.runWithTrace("req-1", null))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> TraceContext.callWithTrace("req-1", null))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    class TracingHttpHandlerDecoratorTests {

        @Test
        void shouldEnforceNullDelegate() {
            assertThatThrownBy(() -> new TracingHttpHandlerDecorator(null))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        void shouldPropagateIncomingTraceIdHeader() throws Exception {
            var innerHandler = new ModalCloseHandler();
            var decorator = new TracingHttpHandlerDecorator(innerHandler);
            assertThat(decorator.getDelegate()).isSameAs(innerHandler);

            var exchange = new FakeHttpExchange("GET", "/api/modal/close");
            exchange.getRequestHeaders().set("X-Request-ID", "req-custom-client-555");

            decorator.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            assertThat(exchange.getResponseHeaders().getFirst("X-Request-ID"))
                    .isEqualTo("req-custom-client-555");
        }

        @Test
        void shouldGenerateTraceIdWhenHeaderIsMissing() throws Exception {
            var innerHandler = new ModalCloseHandler();
            var decorator = new TracingHttpHandlerDecorator(innerHandler);

            var exchange = new FakeHttpExchange("GET", "/api/modal/close");

            decorator.handle(exchange);

            assertThat(exchange.getResponseCode()).isEqualTo(200);
            var responseTraceHeader = exchange.getResponseHeaders().getFirst("X-Request-ID");
            assertThat(responseTraceHeader).isNotNull();
            assertThat(responseTraceHeader).startsWith("req-");
        }

        @Test
        void shouldWrapIOExceptionFromDelegateInRuntimeException() {
            var throwingHandler =
                    new TracingHttpHandlerDecorator(
                            ex -> {
                                throw new IOException("Simulated network stream failure");
                            });

            var exchange = new FakeHttpExchange("GET", "/api/modal/close");

            assertThatThrownBy(() -> throwingHandler.handle(exchange))
                    .isInstanceOf(RuntimeException.class)
                    .hasMessageContaining("HTTP handler execution failed");
        }
    }

    @Nested
    class StructuredConcurrencyInheritanceTests {

        @Test
        void shouldInheritTraceIdAcrossVirtualThreadsInStructuredTaskScope() {
            var childCapturedId = new AtomicReference<String>();

            TraceContext.runWithTrace(
                    "req-parent-777",
                    () -> {
                        try (var scope =
                                StructuredTaskScope.open(StructuredTaskScope.Joiner.awaitAll())) {
                            scope.fork(
                                    () -> {
                                        childCapturedId.set(TraceContext.currentTraceId());
                                        return null;
                                    });
                            scope.join();
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                    });

            assertThat(childCapturedId.get()).isEqualTo("req-parent-777");
        }
    }

    @Nested
    class TraceLoggerTests {

        @Test
        void shouldInstantiateAndDelegateSystemLoggerMethods() {
            var loggerByName = TraceLogger.getLogger("test-logger");
            var loggerByClass = TraceLogger.getLogger(ScopedValueTracingTest.class);

            assertThat(loggerByName).isNotNull();
            assertThat(loggerByClass).isNotNull();
            assertThat(loggerByName.getDelegate()).isNotNull();

            assertThatThrownBy(() -> TraceLogger.getLogger((Class<?>) null))
                    .isInstanceOf(NullPointerException.class);

            TraceContext.runWithTrace(
                    "req-log-test",
                    () -> {
                        loggerByName.info("Test info message");
                        loggerByName.info("Test info with parameter: {0}", "param");
                        loggerByName.warning("Test warning message");
                        loggerByName.warning("Test warning with parameter: {0}", "param");
                        loggerByName.error(
                                "Test error with throwable", new RuntimeException("test error"));
                        loggerByName.error("Test error with parameter: {0}", "param");
                        loggerByName.log(Logger.Level.INFO, "Direct log level message");
                        loggerByName.log(
                                Logger.Level.INFO,
                                "Direct log level message with param: {0}",
                                "p1");
                        loggerByName.log(
                                Logger.Level.ERROR,
                                "Direct log level message with throwable",
                                new RuntimeException("err"));
                    });
        }

        @Test
        void shouldHandleJulLevelConversions() {
            var logger = TraceLogger.getLogger("jul-logger");

            TraceContext.runWithTrace(
                    "req-jul-test",
                    () -> {
                        logger.log(Level.SEVERE, "Severe message");
                        logger.log(Level.SEVERE, "Severe message with param {0}", "val");
                        logger.log(
                                Level.SEVERE,
                                "Severe message with throwable",
                                new RuntimeException());

                        logger.log(Level.WARNING, "Warning message");
                        logger.log(Level.WARNING, "Warning message with param {0}", "val");
                        logger.log(
                                Level.WARNING,
                                "Warning message with throwable",
                                new RuntimeException());

                        logger.log(Level.INFO, "Info message");
                        logger.log(Level.INFO, "Info message with param {0}", "val");
                        logger.log(
                                Level.INFO, "Info message with throwable", new RuntimeException());

                        logger.log(Level.FINE, "Fine message");
                        logger.log(Level.FINE, "Fine message with param {0}", "val");
                        logger.log(
                                Level.FINE, "Fine message with throwable", new RuntimeException());

                        logger.log(Level.FINER, "Finer message");
                        logger.log(Level.FINER, "Finer message with param {0}", "val");
                        logger.log(
                                Level.FINER,
                                "Finer message with throwable",
                                new RuntimeException());

                        logger.log((Level) null, "Null level message");
                        logger.log((Level) null, "Null level with param {0}", "val");
                        logger.log(
                                (Level) null, "Null level with throwable", new RuntimeException());
                    });
        }
    }
}
