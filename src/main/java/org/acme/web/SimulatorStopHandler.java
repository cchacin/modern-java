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

public class SimulatorStopHandler implements HttpHandler {

    private static final Logger LOGGER = System.getLogger(SimulatorStopHandler.class.getName());

    private final Runnable simulatorStopper;

    public SimulatorStopHandler(Runnable simulatorStopper) {
        this.simulatorStopper =
                Objects.requireNonNull(simulatorStopper, "Simulator stopper cannot be null");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        LOGGER.log(Level.INFO, "HTTP request received to STOP sensor simulator network");
        simulatorStopper.run();

        // Return updated control panel fragment, plus the status badge OOB update
        var response =
                HubServer.renderControlsPanel(false) + "\n" + HubServer.renderStatusBadge(false);
        var responseBytes = response.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, responseBytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(responseBytes);
        }
    }
}
