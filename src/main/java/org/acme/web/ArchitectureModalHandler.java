package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Handles HTTP GET /api/architecture requests. Renders an interactive glassmorphic modal detailing
 * the 4 core Modern Java (JDK 26) architecture pillars for hackathon judges.
 */
public final class ArchitectureModalHandler implements HttpHandler {

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        var modalHtml =
                """
                <link rel="stylesheet" href="/main.css">
                <div class="modal-overlay" id="architecture-modal" role="dialog" aria-modal="true" aria-labelledby="architecture-modal-title">
                    <div class="modal-card">

                        <!-- Header -->
                        <div style="display: flex; align-items: center; justify-content: space-between; padding-bottom: 1rem; border-bottom: 1px solid var(--border-card); margin-bottom: 1.5rem;">
                            <div style="display: flex; align-items: center; gap: 0.75rem;">
                                <div style="width: 42px; height: 42px; border-radius: 12px; background: rgba(168, 85, 247, 0.15); border: 1px solid rgba(168, 85, 247, 0.3); display: flex; align-items: center; justify-content: center; font-size: 1.25rem;" aria-hidden="true">
                                    🏛️
                                </div>
                                <div>
                                    <h3 id="architecture-modal-title" style="font-size: 1.15rem; font-weight: 700; color: #ffffff; font-family: var(--font-mono); margin: 0;">JDK 26 Architecture Pipeline</h3>
                                    <p style="font-size: 0.75rem; color: var(--text-sub); font-family: var(--font-mono); margin: 0;">4 Core JEP Technical Blueprint & Implementation Reference</p>
                                </div>
                            </div>
                            <button hx-get="/api/modal/close" hx-target="#modal-container" hx-swap="innerHTML" class="modal-close-icon" title="Close Modal (Esc)" aria-label="Close architecture modal dialog">
                                ✕
                            </button>
                        </div>

                        <!-- 4 Core JEP Pillars Grid -->
                        <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 1rem; margin-bottom: 1.5rem;">

                            <div class="card" style="background: rgba(15, 23, 42, 0.6); border-color: rgba(249, 115, 22, 0.35); padding: 1.25rem; display: flex; flex-direction: column; gap: 0.5rem;">
                                <div style="display: flex; align-items: center; justify-content: space-between;">
                                    <span style="font-size: 0.75rem; font-family: var(--font-mono); font-weight: 700; color: var(--orange); text-transform: uppercase;">1. Ingestion & Tasks</span>
                                    <span class="badge" style="color: var(--orange); border-color: rgba(249, 115, 22, 0.3);">JEP 444 & JEP 525</span>
                                </div>
                                <h4 style="font-size: 0.95rem; font-weight: 700; color: #ffffff; margin: 0;">Virtual Threads & Structured Concurrency</h4>
                                <p style="font-size: 0.8rem; color: var(--text-sub); line-height: 1.5; margin: 0;">
                                    Executes thousands of concurrent sensor stream loops without thread starvation using <code style="color: #fdba74; background: rgba(249, 115, 22, 0.1); padding: 0.1rem 0.3rem; border-radius: 4px;">Thread.ofVirtual()</code> and scoped task lifetimes.
                                </p>
                            </div>

                            <div class="card" style="background: rgba(15, 23, 42, 0.6); border-color: rgba(99, 102, 241, 0.35); padding: 1.25rem; display: flex; flex-direction: column; gap: 0.5rem;">
                                <div style="display: flex; align-items: center; justify-content: space-between;">
                                    <span style="font-size: 0.75rem; font-family: var(--font-mono); font-weight: 700; color: var(--indigo); text-transform: uppercase;">2. Stream Processing</span>
                                    <span class="badge" style="color: var(--indigo); border-color: rgba(99, 102, 241, 0.3);">JEP 461</span>
                                </div>
                                <h4 style="font-size: 0.95rem; font-weight: 700; color: #ffffff; margin: 0;">Custom Stream Gatherers</h4>
                                <p style="font-size: 0.8rem; color: var(--text-sub); line-height: 1.5; margin: 0;">
                                    Stateful intermediate stream operations calculating sliding window moving averages dynamically over sensor streams: <code style="color: #c7d2fe; background: rgba(99, 102, 241, 0.1); padding: 0.1rem 0.3rem; border-radius: 4px;">stream.gather(movingAverage(5))</code>.
                                </p>
                            </div>

                            <div class="card" style="background: rgba(15, 23, 42, 0.6); border-color: rgba(168, 85, 247, 0.35); padding: 1.25rem; display: flex; flex-direction: column; gap: 0.5rem;">
                                <div style="display: flex; align-items: center; justify-content: space-between;">
                                    <span style="font-size: 0.75rem; font-family: var(--font-mono); font-weight: 700; color: var(--purple); text-transform: uppercase;">3. Hardware Math</span>
                                    <span class="badge" style="color: var(--purple); border-color: rgba(168, 85, 247, 0.3);">JEP 469 (Vector API)</span>
                                </div>
                                <h4 style="font-size: 0.95rem; font-weight: 700; color: #ffffff; margin: 0;">SIMD Linear Regression</h4>
                                <p style="font-size: 0.8rem; color: var(--text-sub); line-height: 1.5; margin: 0;">
                                    Vectorized parallel computations on CPU 256/512-bit register lanes for instant linear forecasting of environmental trend lines.
                                </p>
                            </div>

                            <div class="card" style="background: rgba(15, 23, 42, 0.6); border-color: rgba(16, 185, 129, 0.35); padding: 1.25rem; display: flex; flex-direction: column; gap: 0.5rem;">
                                <div style="display: flex; align-items: center; justify-content: space-between;">
                                    <span style="font-size: 0.75rem; font-family: var(--font-mono); font-weight: 700; color: var(--emerald); text-transform: uppercase;">4. Delivery, Tracing & UI</span>
                                    <span class="badge" style="color: var(--emerald); border-color: rgba(16, 185, 129, 0.3);">JEP 487, 517 & 530</span>
                                </div>
                                <h4 style="font-size: 0.95rem; font-weight: 700; color: #ffffff; margin: 0;">Scoped Values Tracing & SSE Monads</h4>
                                <p style="font-size: 0.8rem; color: var(--text-sub); line-height: 1.5; margin: 0;">
                                    Binds request-scoped <code style="color: #a7f3d0; background: rgba(16, 185, 129, 0.1); padding: 0.1rem 0.3rem; border-radius: 4px;">TRACE_ID</code> context (JEP 487) across Virtual Threads without ThreadLocal leaks, streaming SSE fragments via sealed <code style="color: #a7f3d0; background: rgba(16, 185, 129, 0.1); padding: 0.1rem 0.3rem; border-radius: 4px;">Result&lt;Reading, Alert&gt;</code> monads.
                                </p>
                            </div>

                        </div>

                        <!-- Footer Actions -->
                        <div style="display: flex; align-items: center; justify-content: flex-end; padding-top: 1rem; border-top: 1px solid var(--border-card);">
                            <button hx-get="/api/modal/close" hx-target="#modal-container" hx-swap="innerHTML" class="btn btn-secondary">
                                Close Architecture View
                            </button>
                        </div>
                    </div>
                </div>
                """;

        var bytes = modalHtml.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
