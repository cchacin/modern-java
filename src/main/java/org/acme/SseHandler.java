package org.acme;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

public class SseHandler implements HttpHandler {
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
