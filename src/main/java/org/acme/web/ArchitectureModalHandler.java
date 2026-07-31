package org.acme.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.acme.analysis.*;
import org.acme.model.*;

/**
 * Handles HTTP GET /api/architecture requests. Renders an interactive glassmorphic modal detailing
 * the full Modern Java (JDK 26) architecture pipeline for hackathon judges.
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
                <div class="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-md transition-all" id="architecture-modal" style="position: fixed; top: 0; left: 0; right: 0; bottom: 0; z-index: 9999; display: flex; align-items: center; justify-content: center; background-color: rgba(2, 6, 23, 0.85); backdrop-filter: blur(12px); -webkit-backdrop-filter: blur(12px); padding: 1rem;">
                    <div class="relative w-full max-w-4xl glass-card rounded-2xl border border-white/10 p-6 shadow-[0_0_50px_rgba(0,0,0,0.8)] overflow-hidden" style="position: relative; width: 100%%; max-width: 56rem; max-height: 90vh; overflow-y: auto;">

                        <!-- Header -->
                        <div class="flex items-center justify-between pb-4 border-b border-white/10 mb-6">
                            <div class="flex items-center gap-3">
                                <div class="w-10 h-10 rounded-xl bg-purple-500/10 border border-purple-500/30 flex items-center justify-center text-xl">
                                    🏛️
                                </div>
                                <div>
                                    <h3 class="text-lg font-bold text-white tracking-tight font-mono">JDK 26 Architecture Pipeline</h3>
                                    <p class="text-xs text-slate-400 font-mono">Modern Java in the Wild — System Technical Blueprint</p>
                                </div>
                            </div>
                            <button hx-get="/api/modal/close" hx-target="#modal-container" hx-swap="innerHTML" class="w-8 h-8 rounded-lg bg-white/5 hover:bg-white/10 text-slate-400 hover:text-white flex items-center justify-center font-bold text-sm transition-all">
                                ✕
                            </button>
                        </div>

                        <!-- Architecture Pipeline Grid -->
                        <div class="grid grid-cols-1 sm:grid-cols-2 gap-4 mb-6">

                            <div class="p-4 rounded-xl bg-slate-900/50 border border-orange-500/30 flex flex-col gap-2">
                                <div class="flex items-center justify-between">
                                    <span class="text-xs font-mono font-bold text-orange-400 uppercase">1. Ingestion & Tasks</span>
                                    <span class="px-2 py-0.5 rounded bg-orange-500/20 text-orange-300 font-mono text-[10px]">JEP 444 & JEP 525</span>
                                </div>
                                <h4 class="text-sm font-bold text-white">Virtual Threads & Structured Concurrency</h4>
                                <p class="text-xs text-slate-400 leading-relaxed">
                                    Executes thousands of concurrent sensor stream loops without thread starvation using <code class="text-orange-300">Thread.ofVirtual()</code> and scoped task lifetimes.
                                </p>
                            </div>

                            <div class="p-4 rounded-xl bg-slate-900/50 border border-indigo-500/30 flex flex-col gap-2">
                                <div class="flex items-center justify-between">
                                    <span class="text-xs font-mono font-bold text-indigo-400 uppercase">2. Stream Processing</span>
                                    <span class="px-2 py-0.5 rounded bg-indigo-500/20 text-indigo-300 font-mono text-[10px]">JEP 461</span>
                                </div>
                                <h4 class="text-sm font-bold text-white">Custom Stream Gatherers</h4>
                                <p class="text-xs text-slate-400 leading-relaxed">
                                    Stateful intermediate stream operations calculating sliding window moving averages dynamically over sensor streams: <code class="text-indigo-300">stream.gather(movingAverage(5))</code>.
                                </p>
                            </div>

                            <div class="p-4 rounded-xl bg-slate-900/50 border border-purple-500/30 flex flex-col gap-2">
                                <div class="flex items-center justify-between">
                                    <span class="text-xs font-mono font-bold text-purple-400 uppercase">3. Hardware Math</span>
                                    <span class="px-2 py-0.5 rounded bg-purple-500/20 text-purple-300 font-mono text-[10px]">JEP 469 (Vector API)</span>
                                </div>
                                <h4 class="text-sm font-bold text-white">SIMD Linear Regression</h4>
                                <p class="text-xs text-slate-400 leading-relaxed">
                                    Vectorized parallel computations on CPU 256/512-bit register lanes for instant linear forecasting of environmental trend lines.
                                </p>
                            </div>

                            <div class="p-4 rounded-xl bg-slate-900/50 border border-emerald-500/30 flex flex-col gap-2">
                                <div class="flex items-center justify-between">
                                    <span class="text-xs font-mono font-bold text-emerald-400 uppercase">4. Delivery & UI</span>
                                    <span class="px-2 py-0.5 rounded bg-emerald-500/20 text-emerald-300 font-mono text-[10px]">JEP 517 & Sealed Types</span>
                                </div>
                                <h4 class="text-sm font-bold text-white">HTTP/3 SSE & Sealed Result Monad</h4>
                                <p class="text-xs text-slate-400 leading-relaxed">
                                    Pushes live OOB HTML fragments down SSE connections using strongly-typed sealed <code class="text-emerald-300">Result&lt;Reading, Alert&gt;</code> monad pattern.
                                </p>
                            </div>

                        </div>

                        <!-- Footer Actions -->
                        <div class="flex items-center justify-end pt-4 border-t border-white/10">
                            <button hx-get="/api/modal/close" hx-target="#modal-container" hx-swap="innerHTML" class="px-4 py-2 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 text-xs font-mono font-medium transition-all">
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
