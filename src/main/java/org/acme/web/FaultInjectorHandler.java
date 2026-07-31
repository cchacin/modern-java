package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.Consumer;
import org.acme.analysis.*;
import org.acme.model.*;

public class FaultInjectorHandler implements HttpHandler {

    private static final Logger LOGGER = System.getLogger(FaultInjectorHandler.class.getName());

    private final Consumer<FaultType> faultInjector;

    public FaultInjectorHandler(Consumer<FaultType> faultInjector) {
        this.faultInjector = Objects.requireNonNull(faultInjector, "faultInjector cannot be null");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        var query = exchange.getRequestURI().getQuery();
        var faultType = FaultType.NONE;

        if (query != null && query.contains("type=")) {
            var typeStr = query.split("type=")[1].split("&")[0];
            try {
                faultType = FaultType.valueOf(typeStr.toUpperCase());
            } catch (IllegalArgumentException ignored) {
            }
        }

        LOGGER.log(Level.INFO, "Fault injection requested via UI/API: {0}", faultType);
        faultInjector.accept(faultType);

        var response =
                "<div class=\"text-xs text-amber-400 font-semibold animate-pulse py-1\">⚡ Fault injected: "
                        + faultType.name()
                        + "</div>";
        var bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
