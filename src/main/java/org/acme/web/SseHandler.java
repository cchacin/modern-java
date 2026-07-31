package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.io.PrintWriter;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import org.acme.analysis.*;
import org.acme.model.*;

public class SseHandler implements HttpHandler {

    private static final Logger LOGGER = System.getLogger(SseHandler.class.getName());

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
        var remoteAddr = "client";
        try {
            if (exchange.getRemoteAddress() != null) {
                remoteAddr = exchange.getRemoteAddress().toString();
            }
        } catch (Exception ignored) {
        }
        LOGGER.log(
                Level.INFO,
                "New SSE client connected from {0}. Active SSE clients: {1}",
                remoteAddr,
                sseClients.size());

        writer.printf("event: ping%ndata: connection established%n%n");
        writer.flush();
    }
}
