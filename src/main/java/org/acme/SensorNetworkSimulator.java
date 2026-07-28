package org.acme;

import java.util.List;
import java.util.concurrent.StructuredTaskScope;

public final class SensorNetworkSimulator {

    private final TelemetryAnalyzer analyzer;
    private final List<SensorDevice> devices;
    private Thread managerThread;
    private volatile boolean running = false;

    public SensorNetworkSimulator(TelemetryAnalyzer analyzer) {
        if (analyzer == null) {
            throw new IllegalArgumentException("Analyzer cannot be null");
        }
        this.analyzer = analyzer;
        this.devices =
                List.of(
                        new SensorDevice(
                                "living-room-temp", SensorType.TEMPERATURE, 1000, 21.5, 0.5, 0.02),
                        new SensorDevice(
                                "kitchen-temp", SensorType.TEMPERATURE, 1200, 23.0, 1.0, 0.03),
                        new SensorDevice(
                                "bathroom-humidity", SensorType.HUMIDITY, 1500, 50.0, 2.0, 0.02),
                        new SensorDevice(
                                "main-power-meter",
                                SensorType.POWER_CONSUMPTION,
                                500,
                                800.0,
                                100.0,
                                0.01),
                        new SensorDevice(
                                "living-room-aqi", SensorType.AIR_QUALITY, 2000, 18.0, 3.0, 0.02));
    }

    public SensorNetworkSimulator(TelemetryAnalyzer analyzer, List<SensorDevice> devices) {
        if (analyzer == null) {
            throw new IllegalArgumentException("Analyzer cannot be null");
        }
        if (devices == null || devices.isEmpty()) {
            throw new IllegalArgumentException("Devices cannot be null or empty");
        }
        this.analyzer = analyzer;
        this.devices = List.copyOf(devices);
    }

    /**
     * Starts the sensor simulation network. Uses StructuredTaskScope to coordinate concurrent
     * sensor runner threads (virtual threads).
     */
    public synchronized void start() {
        if (running) {
            return;
        }
        running = true;

        managerThread =
                Thread.ofVirtual()
                        .name("sensor-simulation-manager")
                        .start(
                                () -> {
                                    try (var scope =
                                            StructuredTaskScope.open(
                                                    StructuredTaskScope.Joiner.awaitAll())) {
                                        for (SensorDevice device : devices) {
                                            scope.fork(
                                                    () -> {
                                                        while (running
                                                                && !Thread.currentThread()
                                                                        .isInterrupted()) {
                                                            try {
                                                                SensorReading reading =
                                                                        device.generateReading();
                                                                analyzer.analyze(reading);
                                                                Thread.sleep(
                                                                        device.getIntervalMillis());
                                                            } catch (InterruptedException e) {
                                                                Thread.currentThread().interrupt();
                                                                break;
                                                            } catch (Exception e) {
                                                                // Prevent one failing sensor from
                                                                // stopping the simulation
                                                                System.err.printf(
                                                                        "Error in sensor simulator '%s': %s%n",
                                                                        device.getId(),
                                                                        e.getMessage());
                                                            }
                                                        }
                                                        return null;
                                                    });
                                        }

                                        // Block the manager thread until stopped or interrupted
                                        while (running && !Thread.currentThread().isInterrupted()) {
                                            try {
                                                Thread.sleep(100);
                                            } catch (InterruptedException e) {
                                                Thread.currentThread().interrupt();
                                                break;
                                            }
                                        }

                                        // Signal all sensors to stop
                                        running = false;

                                        // Join the scope before exiting try-with-resources to avoid
                                        // IllegalStateException
                                        try {
                                            scope.join();
                                        } catch (InterruptedException e) {
                                            Thread.currentThread().interrupt();
                                        }

                                    } catch (Exception e) {
                                        System.err.printf(
                                                "Sensor network manager encountered error: %s%n",
                                                e.getMessage());
                                    }
                                });
    }

    /** Stops the simulation and shuts down all sensor tasks. */
    public synchronized void stop() {
        if (!running) {
            return;
        }
        running = false;
        if (managerThread != null) {
            managerThread.interrupt();
            try {
                managerThread.join(2000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            managerThread = null;
        }
    }

    public boolean isRunning() {
        return running;
    }

    public List<SensorDevice> getDevices() {
        return devices;
    }
}
