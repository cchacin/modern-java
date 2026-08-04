package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Handles HTTP GET /api/architecture requests. Renders an interactive glassmorphic modal detailing
 * all Modern Java (JDK 21–26) JEPs showcased in the system.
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
                <div class="modal-overlay" id="architecture-modal">
                    <div class="modal-card">

                        <!-- Header -->
                        <div style="display: flex; align-items: center; justify-content: space-between; padding-bottom: 1rem; border-bottom: 1px solid var(--border-card); margin-bottom: 1.5rem;">
                            <div style="display: flex; align-items: center; gap: 0.75rem;">
                                <div style="width: 42px; height: 42px; border-radius: 12px; background: rgba(168, 85, 247, 0.15); border: 1px solid rgba(168, 85, 247, 0.3); display: flex; align-items: center; justify-content: center; font-size: 1.25rem;">
                                    🏛️
                                </div>
                                <div>
                                    <h3 style="font-size: 1.15rem; font-weight: 700; color: #ffffff; font-family: var(--font-mono); margin: 0;">JDK 26 Architecture Pipeline</h3>
                                    <p style="font-size: 0.75rem; color: var(--text-sub); font-family: var(--font-mono); margin: 0;">Complete JEP Reference & Technical Implementation Blueprint</p>
                                </div>
                            </div>
                            <button hx-get="/api/modal/close" hx-target="#modal-container" hx-swap="innerHTML" class="modal-close-icon" title="Close Modal (Esc)">
                                ✕
                            </button>
                        </div>

                        <!-- 6-JEP Grid -->
                        <div style="display: grid; grid-template-columns: repeat(auto-fit, minmax(260px, 1fr)); gap: 1rem; margin-bottom: 1.5rem;">

                            <div class="card" style="background: rgba(15, 23, 42, 0.6); border-color: rgba(249, 115, 22, 0.35); padding: 1.25rem; display: flex; flex-direction: column; gap: 0.5rem;">
                                <div style="display: flex; align-items: center; justify-content: space-between;">
                                    <span style="font-size: 0.75rem; font-family: var(--font-mono); font-weight: 700; color: var(--orange); text-transform: uppercase;">1. Concurrency</span>
                                    <span class="badge" style="color: var(--orange); border-color: rgba(249, 115, 22, 0.3);">JEP 444 & JEP 525</span>
                                </div>
                                <h4 style="font-size: 0.95rem; font-weight: 700; color: #ffffff; margin: 0;">Virtual Threads & Structured Concurrency</h4>
                                <p style="font-size: 0.8rem; color: var(--text-sub); line-height: 1.5; margin: 0;">
                                    Executes thousands of lightweight sensor loops using <code style="color: var(--orange); background: rgba(249, 115, 22, 0.1); padding: 0.1rem 0.3rem; border-radius: 4px;">Thread.ofVirtual()</code> & scoped task scopes without thread starvation.
                                </p>
                            </div>

                            <div class="card" style="background: rgba(15, 23, 42, 0.6); border-color: rgba(99, 102, 241, 0.35); padding: 1.25rem; display: flex; flex-direction: column; gap: 0.5rem;">
                                <div style="display: flex; align-items: center; justify-content: space-between;">
                                    <span style="font-size: 0.75rem; font-family: var(--font-mono); font-weight: 700; color: var(--indigo); text-transform: uppercase;">2. Stream Processing</span>
                                    <span class="badge" style="color: var(--indigo); border-color: rgba(99, 102, 241, 0.3);">JEP 461</span>
                                </div>
                                <h4 style="font-size: 0.95rem; font-weight: 700; color: #ffffff; margin: 0;">Custom Stream Gatherers</h4>
                                <p style="font-size: 0.8rem; color: var(--text-sub); line-height: 1.5; margin: 0;">
                                    Stateful intermediate stream operations calculating sliding window moving averages dynamically over sensor streams: <code style="color: var(--indigo); background: rgba(99, 102, 241, 0.1); padding: 0.1rem 0.3rem; border-radius: 4px;">stream.gather(movingAverage(5))</code>.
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
                                    <span style="font-size: 0.75rem; font-family: var(--font-mono); font-weight: 700; color: var(--emerald); text-transform: uppercase;">4. Lazy Initialization</span>
                                    <span class="badge" style="color: var(--emerald); border-color: rgba(16, 185, 129, 0.3);">JEP 526</span>
                                </div>
                                <h4 style="font-size: 0.95rem; font-weight: 700; color: #ffffff; margin: 0;">Lazy Constants & Caching</h4>
                                <p style="font-size: 0.8rem; color: var(--text-sub); line-height: 1.5; margin: 0;">
                                    Performance-focused, on-demand initialization of unmodifiable template assets in <code style="color: var(--emerald); background: rgba(16, 185, 129, 0.1); padding: 0.1rem 0.3rem; border-radius: 4px;">StaticFileHandler</code>.
                                </p>
                            </div>

                            <div class="card" style="background: rgba(15, 23, 42, 0.6); border-color: rgba(59, 130, 246, 0.35); padding: 1.25rem; display: flex; flex-direction: column; gap: 0.5rem;">
                                <div style="display: flex; align-items: center; justify-content: space-between;">
                                    <span style="font-size: 0.75rem; font-family: var(--font-mono); font-weight: 700; color: var(--blue); text-transform: uppercase;">5. Networking & SSE</span>
                                    <span class="badge" style="color: var(--blue); border-color: rgba(59, 130, 246, 0.3);">JEP 517</span>
                                </div>
                                <h4 style="font-size: 0.95rem; font-weight: 700; color: #ffffff; margin: 0;">HTTP/3 Client & SSE Transport</h4>
                                <p style="font-size: 0.8rem; color: var(--text-sub); line-height: 1.5; margin: 0;">
                                    Pushes live OOB HTML fragments over SSE connections to HTMX frontend using non-blocking virtual thread channels.
                                </p>
                            </div>

                            <div class="card" style="background: rgba(15, 23, 42, 0.6); border-color: rgba(245, 158, 11, 0.35); padding: 1.25rem; display: flex; flex-direction: column; gap: 0.5rem;">
                                <div style="display: flex; align-items: center; justify-content: space-between;">
                                    <span style="font-size: 0.75rem; font-family: var(--font-mono); font-weight: 700; color: var(--amber); text-transform: uppercase;">6. Language Features</span>
                                    <span class="badge" style="color: var(--amber); border-color: rgba(245, 158, 11, 0.3);">JEP 530 & JDK 21 Records</span>
                                </div>
                                <h4 style="font-size: 0.95rem; font-weight: 700; color: #ffffff; margin: 0;">Pattern Matching & Sealed Results</h4>
                                <p style="font-size: 0.8rem; color: var(--text-sub); line-height: 1.5; margin: 0;">
                                    Polymorphic anomaly detection & sealed <code style="color: var(--amber); background: rgba(245, 158, 11, 0.1); padding: 0.1rem 0.3rem; border-radius: 4px;">Result&lt;T, E&gt;</code> monadic error handling pipelines.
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
