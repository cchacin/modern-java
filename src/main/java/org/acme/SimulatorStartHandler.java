package org.acme;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

public class SimulatorStartHandler implements HttpHandler {
    private final Runnable simulatorStarter;

    public SimulatorStartHandler(Runnable simulatorStarter) {
        this.simulatorStarter =
                Objects.requireNonNull(simulatorStarter, "Simulator starter cannot be null");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        simulatorStarter.run();

        // Return updated control panel fragment, plus the status badge OOB update
        var response =
                HubServer.renderControlsPanel(true) + "\n" + HubServer.renderStatusBadge(true);
        var responseBytes = response.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, responseBytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(responseBytes);
        }
    }
}
