package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.util.Objects;
import org.acme.util.TraceContext;

/**
 * HttpHandler decorator that intercepts incoming HTTP requests, extracts or generates an
 * X-Request-ID trace header, binds it to a JDK 26 ScopedValue context for the duration of the
 * request, and sets the X-Request-ID response header.
 */
public final class TracingHttpHandlerDecorator implements HttpHandler {

    private final HttpHandler delegate;

    public TracingHttpHandlerDecorator(HttpHandler delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate handler cannot be null");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        var incomingTraceId = exchange.getRequestHeaders().getFirst("X-Request-ID");

        TraceContext.runWithTrace(
                incomingTraceId,
                () -> {
                    var activeTraceId = TraceContext.currentTraceId();
                    exchange.getResponseHeaders().set("X-Request-ID", activeTraceId);
                    try {
                        delegate.handle(exchange);
                    } catch (IOException e) {
                        throw new RuntimeException("HTTP handler execution failed", e);
                    }
                });
    }

    public HttpHandler getDelegate() {
        return delegate;
    }
}
