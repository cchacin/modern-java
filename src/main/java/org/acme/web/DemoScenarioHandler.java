package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.acme.analysis.*;
import org.acme.model.*;

/**
 * Handles HTTP POST /api/scenario/demo requests. Spawns a background Virtual Thread that executes a
 * timed 12-second multi-stage fault scenario (Temp Spike -> Fire Hazard -> Recovery) and
 * automatically stops the simulator network when completed.
 */
public final class DemoScenarioHandler implements HttpHandler {

    private static final Logger LOGGER = Logger.getLogger(DemoScenarioHandler.class.getName());

    @FunctionalInterface
    public interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    private final Runnable simulatorStarter;
    private final Runnable simulatorStopper;
    private final Consumer<FaultType> faultInjector;
    private final Runnable alertsClearer;
    private final BiConsumer<String, String> sseBroadcaster;
    private final Supplier<String> stoppedControlsSupplier;
    private final long stageDelayMs;
    private final Sleeper sleeper;

    public DemoScenarioHandler(
            Runnable simulatorStarter,
            Runnable simulatorStopper,
            Consumer<FaultType> faultInjector,
            Runnable alertsClearer,
            BiConsumer<String, String> sseBroadcaster,
            Supplier<String> stoppedControlsSupplier) {
        this(
                simulatorStarter,
                simulatorStopper,
                faultInjector,
                alertsClearer,
                sseBroadcaster,
                stoppedControlsSupplier,
                3000L,
                Thread::sleep);
    }

    public DemoScenarioHandler(
            Runnable simulatorStarter,
            Runnable simulatorStopper,
            Consumer<FaultType> faultInjector,
            Runnable alertsClearer,
            BiConsumer<String, String> sseBroadcaster,
            Supplier<String> stoppedControlsSupplier,
            long stageDelayMs,
            Sleeper sleeper) {
        this.simulatorStarter =
                Objects.requireNonNull(simulatorStarter, "simulatorStarter cannot be null");
        this.simulatorStopper =
                Objects.requireNonNull(simulatorStopper, "simulatorStopper cannot be null");
        this.faultInjector = Objects.requireNonNull(faultInjector, "faultInjector cannot be null");
        this.alertsClearer = Objects.requireNonNull(alertsClearer, "alertsClearer cannot be null");
        this.sseBroadcaster =
                Objects.requireNonNull(sseBroadcaster, "sseBroadcaster cannot be null");
        this.stoppedControlsSupplier =
                Objects.requireNonNull(
                        stoppedControlsSupplier, "stoppedControlsSupplier cannot be null");
        this.stageDelayMs = stageDelayMs;
        this.sleeper = Objects.requireNonNull(sleeper, "sleeper cannot be null");
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        LOGGER.info("HTTP request received to launch 12-Second Judge Auto-Demo Scenario");

        // Spawn a background Virtual Thread to run the timed demo sequence
        Thread.ofVirtual()
                .name("judge-auto-demo-scenario")
                .start(
                        () -> {
                            try {
                                simulatorStarter.run();
                                sleeper.sleep(stageDelayMs);

                                faultInjector.accept(FaultType.TEMP_SPIKE);
                                sleeper.sleep(stageDelayMs);

                                faultInjector.accept(FaultType.FIRE_HAZARD);
                                sleeper.sleep(stageDelayMs);

                                faultInjector.accept(FaultType.POOR_AQI);
                                sleeper.sleep(stageDelayMs);

                                // Scenario completion (12s elapsed): stop simulator, reset faults &
                                // clear alerts
                                faultInjector.accept(FaultType.NONE);
                                simulatorStopper.run();
                                alertsClearer.run();

                                // Broadcast SSE OOB swaps to restore UI demo button, controls panel
                                // & clear alerts feed
                                var stoppedControlsHtml = stoppedControlsSupplier.get();
                                var oobResetPayload =
                                        """
                                        <div id="demo-banner-status" hx-swap-oob="outerHTML">
                                            <button hx-post="/api/scenario/demo" hx-target="#demo-banner-status" hx-swap="outerHTML" class="px-4 py-2 rounded-xl bg-gradient-to-r from-indigo-600 to-purple-600 hover:from-indigo-500 hover:to-purple-500 text-white font-medium text-xs font-mono transition-all flex items-center gap-2 shadow-[0_0_20px_rgba(99,102,241,0.35)]">
                                                🎬 Run 12s Auto-Demo Scenario
                                            </button>
                                        </div>
                                        <div id="alerts-list" hx-swap-oob="outerHTML" class="flex flex-col gap-4 overflow-y-auto flex-grow pr-1" sse-swap="alert" hx-swap="afterbegin">
                                            <div id="no-alerts-placeholder" class="p-6 rounded-xl bg-slate-900/40 border border-white/5 text-center text-slate-400 font-mono text-xs">
                                                <span class="text-emerald-400 font-bold block mb-1">✓ 12s Auto-Demo Completed</span>
                                                All alerts cleared. Simulator stopped.
                                            </div>
                                        </div>
                                        """
                                                + stoppedControlsHtml.replace(
                                                        "id=\"controls-panel\"",
                                                        "id=\"controls-panel\" hx-swap-oob=\"outerHTML\"");

                                sseBroadcaster.accept("reading", oobResetPayload);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                LOGGER.log(
                                        Level.WARNING, "Judge auto-demo scenario interrupted", e);
                            }
                        });

        var htmlResponse =
                """
                <div id="demo-banner-status" class="flex items-center gap-2 px-3 py-1 rounded-full bg-emerald-500/20 border border-emerald-500/40 text-emerald-300 font-mono text-xs animate-pulse">
                    <span class="w-2 h-2 rounded-full bg-emerald-400"></span>
                    <span>🎬 Auto-Demo Running (12s): Temp Spike ➔ Fire Hazard ➔ Recovery</span>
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
