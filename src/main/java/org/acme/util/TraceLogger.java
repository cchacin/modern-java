package org.acme.util;

import java.lang.System.Logger;
import java.util.Objects;
import java.util.logging.Level;

/**
 * Modern Java 26 logger wrapper around System.Logger that automatically enriches all log messages
 * with the active JDK 26 ScopedValue request trace ID context (JEP 487).
 */
public final class TraceLogger {

    private final Logger delegate;

    private TraceLogger(Logger delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate logger cannot be null");
    }

    public static TraceLogger getLogger(String name) {
        return new TraceLogger(System.getLogger(name));
    }

    public static TraceLogger getLogger(Class<?> clazz) {
        Objects.requireNonNull(clazz, "clazz cannot be null");
        return getLogger(clazz.getName());
    }

    public void log(Logger.Level level, String msg) {
        delegate.log(level, TraceContext.formatLogMessage(msg));
    }

    public void log(Logger.Level level, String msg, Object... params) {
        delegate.log(level, TraceContext.formatLogMessage(msg), params);
    }

    public void log(Logger.Level level, String msg, Throwable thrown) {
        delegate.log(level, TraceContext.formatLogMessage(msg), thrown);
    }

    public void log(Level level, String msg) {
        log(toSystemLevel(level), msg);
    }

    public void log(Level level, String msg, Object... params) {
        log(toSystemLevel(level), msg, params);
    }

    public void log(Level level, String msg, Throwable thrown) {
        log(toSystemLevel(level), msg, thrown);
    }

    public void info(String msg) {
        log(Logger.Level.INFO, msg);
    }

    public void info(String msg, Object... params) {
        log(Logger.Level.INFO, msg, params);
    }

    public void warning(String msg) {
        log(Logger.Level.WARNING, msg);
    }

    public void warning(String msg, Object... params) {
        log(Logger.Level.WARNING, msg, params);
    }

    public void error(String msg, Throwable thrown) {
        log(Logger.Level.ERROR, msg, thrown);
    }

    public void error(String msg, Object... params) {
        log(Logger.Level.ERROR, msg, params);
    }

    public Logger getDelegate() {
        return delegate;
    }

    private static Logger.Level toSystemLevel(Level julLevel) {
        if (julLevel == null) {
            return Logger.Level.INFO;
        }
        int val = julLevel.intValue();
        if (val >= Level.SEVERE.intValue()) {
            return Logger.Level.ERROR;
        }
        if (val >= Level.WARNING.intValue()) {
            return Logger.Level.WARNING;
        }
        if (val >= Level.INFO.intValue()) {
            return Logger.Level.INFO;
        }
        if (val >= Level.FINE.intValue()) {
            return Logger.Level.DEBUG;
        }
        return Logger.Level.TRACE;
    }
}
