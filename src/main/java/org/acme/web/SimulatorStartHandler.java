package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.acme.analysis.*;
import org.acme.model.*;

public class SimulatorStartHandler implements HttpHandler {

    private static final Logger LOGGER = System.getLogger(SimulatorStartHandler.class.getName());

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

        LOGGER.log(Level.INFO, "HTTP request received to START sensor simulator network");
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
