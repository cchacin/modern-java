package org.acme.util;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Request-scoped value context container leveraging JDK 26 Scoped Values (JEP 487) for lightweight,
 * immutable trace context propagation across Virtual Threads and Structured Concurrency scopes.
 */
public final class TraceContext {

    /** ScopedValue container for Request/Trace ID context. */
    public static final ScopedValue<String> TRACE_ID = ScopedValue.newInstance();

    private TraceContext() {}

    /**
     * Gets the current trace ID bound to the active thread scope, or returns "no-trace-id" if
     * unbound.
     */
    public static String currentTraceId() {
        return TRACE_ID.isBound() ? TRACE_ID.get() : "no-trace-id";
    }

    /**
     * Formats a log message with the active trace ID context prefix (e.g. "[traceId=req-a1b2c3d4]
     * Received telemetry").
     */
    public static String formatLogMessage(String message) {
        return "[traceId=" + currentTraceId() + "] " + (message != null ? message : "");
    }

    /**
     * Executes a runnable within a new bound ScopedValue trace context.
     *
     * @param traceId the trace ID to bind, or null/blank to generate an automatic random trace ID
     * @param action the runnable action to execute
     */
    public static void runWithTrace(String traceId, Runnable action) {
        Objects.requireNonNull(action, "action cannot be null");
        var activeId =
                (traceId == null || traceId.isBlank())
                        ? "req-" + UUID.randomUUID().toString().substring(0, 8)
                        : traceId.trim();
        ScopedValue.where(TRACE_ID, activeId).run(action);
    }

    /**
     * Executes a supplier within a new bound ScopedValue trace context and returns its result.
     *
     * @param traceId the trace ID to bind, or null/blank to generate an automatic random trace ID
     * @param supplier the supplier action to execute
     * @param <R> the return type
     * @return the result of the supplier execution
     */
    public static <R> R callWithTrace(String traceId, Supplier<R> supplier) {
        Objects.requireNonNull(supplier, "supplier cannot be null");
        var activeId =
                (traceId == null || traceId.isBlank())
                        ? "req-" + UUID.randomUUID().toString().substring(0, 8)
                        : traceId.trim();
        return ScopedValue.where(TRACE_ID, activeId).call(supplier::get);
    }
}
