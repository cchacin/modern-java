package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.acme.analysis.*;
import org.acme.model.*;

/**
 * Handles HTTP POST /api/scenario/reset requests. Clears all active security alerts, resets fault
 * injector state to NONE, and returns an updated OOB alert feed fragment to instantly restore
 * normal UI telemetry status for hackathon judges.
 */
public final class SystemResetHandler implements HttpHandler {

    private static final Logger LOGGER = Logger.getLogger(SystemResetHandler.class.getName());

    private final Consumer<FaultType> faultInjector;
    private final Runnable alertsClearer;

    public SystemResetHandler(Consumer<FaultType> faultInjector, Runnable alertsClearer) {
        this.faultInjector = Objects.requireNonNull(faultInjector, "faultInjector cannot be null");
        this.alertsClearer = Objects.requireNonNull(alertsClearer, "alertsClearer cannot be null");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        LOGGER.info("HTTP request received to RESET system state and clear alerts");

        faultInjector.accept(FaultType.NONE);
        alertsClearer.run();

        var htmlResponse =
                """
                <div id="alerts-list" class="flex flex-col gap-4 overflow-y-auto flex-grow pr-1" sse-swap="alert" hx-swap="afterbegin">
                    <div id="no-alerts-placeholder" class="p-6 rounded-xl bg-slate-900/40 border border-white/5 text-center text-slate-400 font-mono text-xs">
                        <span class="text-emerald-400 font-bold block mb-1">✓ System Reset Complete</span>
                        All alerts cleared. Simulator restored to nominal baseline.
                    </div>
                </div>
                """;

        var bytes = htmlResponse.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
