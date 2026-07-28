package org.acme;

import java.io.IOException;

public final class App {

    public static void main(String[] args) {
        int port = 8080;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.printf(
                        "Invalid port provided: '%s'. Using default port 8080.%n", args[0]);
            }
        }

        TelemetryAnalyzer analyzer = new TelemetryAnalyzer();
        SensorNetworkSimulator simulator = new SensorNetworkSimulator(analyzer);
        HubServer server = new HubServer(port, analyzer, simulator);

        try {
            server.start();

            // Automatically start the simulator network by default
            simulator.start();
            System.out.println("Sensor simulator network automatically started.");
            System.out.printf("Open your browser and navigate to: http://localhost:%d%n", port);

            // Add shutdown hook for graceful termination
            Runtime.getRuntime()
                    .addShutdownHook(
                            new Thread(
                                    () -> {
                                        System.out.println("\\nShutting down Smart Hub...");
                                        simulator.stop();
                                        server.stop();
                                        System.out.println("Graceful shutdown complete.");
                                    }));

            // Block main thread to keep running
            Thread.currentThread().join();

        } catch (IOException e) {
            System.err.printf("Server failed to start on port %d: %s%n", port, e.getMessage());
        } catch (InterruptedException e) {
            System.out.println("Main thread interrupted. Exiting.");
            Thread.currentThread().interrupt();
        }
    }
}
