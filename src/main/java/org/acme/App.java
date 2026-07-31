package org.acme;

import java.io.IOException;
import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import org.acme.analysis.*;
import org.acme.model.*;
import org.acme.simulator.*;
import org.acme.storage.*;
import org.acme.web.*;

public final class App {

    private static final Logger LOGGER = System.getLogger(App.class.getName());

    public static void main(String[] args) {
        System.setProperty(
                "java.util.logging.SimpleFormatter.format", "[%1$tF %1$tT] [%4$s] %5$s%6$s%n");

        var port = 8080;
        if (args.length > 0) {
            try {
                var parsedPort = Integer.parseInt(args[0]);
                if (parsedPort > 0 && parsedPort <= 65535) {
                    port = parsedPort;
                } else {
                    LOGGER.log(
                            Level.WARNING,
                            "Port number out of range: ''{0}''. Using default port 8080.",
                            args[0]);
                }
            } catch (NumberFormatException e) {
                LOGGER.log(
                        Level.WARNING,
                        "Invalid port provided: ''{0}''. Using default port 8080.",
                        args[0]);
            }
        }

        var jdbcUrl = System.getenv("JDBC_URL");
        if (jdbcUrl == null) {
            jdbcUrl = System.getProperty("jdbc.url");
        }

        var analyzer = JdbcTelemetryRepository.createAnalyzer(jdbcUrl);

        var simulator = new SensorNetworkSimulator(analyzer::analyze);
        var server =
                new HubServer(
                        port,
                        analyzer::getRecentReadings,
                        analyzer::getMovingAverage,
                        analyzer::getPredictedNext,
                        analyzer::getRecentHistory,
                        analyzer::getActiveAlerts,
                        simulator::isRunning,
                        simulator::start,
                        simulator::stop,
                        simulator::injectFault,
                        analyzer::analyze,
                        analyzer::clearAlerts);

        analyzer.addListener(server::onIngestionEvent);

        try {
            server.start();

            // Automatically start the simulator network by default
            simulator.start();
            LOGGER.log(Level.INFO, "Sensor simulator network automatically started.");
            LOGGER.log(Level.INFO, "Open your browser and navigate to: http://localhost:{0}", port);

            // Add shutdown hook for graceful termination
            Runnable shutdownAction =
                    () -> {
                        LOGGER.log(Level.INFO, "Shutting down Smart Hub...");
                        simulator.stop();
                        server.stop();
                        LOGGER.log(Level.INFO, "Graceful shutdown complete.");
                    };
            Runtime.getRuntime().addShutdownHook(new Thread(shutdownAction));

            // Block main thread to keep running
            Thread.currentThread().join();

        } catch (IOException e) {
            LOGGER.log(Level.ERROR, "Server failed to start on port " + port, e);
        } catch (InterruptedException e) {
            LOGGER.log(Level.WARNING, "Main thread interrupted. Exiting.");
            Thread.currentThread().interrupt();
        }
    }
}
