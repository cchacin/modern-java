package org.acme;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.StructuredTaskScope;
import java.util.function.Consumer;

public final class SensorNetworkSimulator {

    private static final Logger LOGGER = System.getLogger(SensorNetworkSimulator.class.getName());

    private final Consumer<SensorReading> readingConsumer;
    private final List<SensorDevice> devices;
    private Thread managerThread;
    private volatile boolean running = false;

    public SensorNetworkSimulator(Consumer<SensorReading> readingConsumer) {
        this(
                readingConsumer,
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
                                "living-room-aqi", SensorType.AIR_QUALITY, 2000, 18.0, 3.0, 0.02)));
    }

    public SensorNetworkSimulator(
            Consumer<SensorReading> readingConsumer, List<SensorDevice> devices) {
        this.readingConsumer =
                Objects.requireNonNull(readingConsumer, "Reading consumer cannot be null");
        this.devices = List.copyOf(Objects.requireNonNull(devices, "Devices list cannot be null"));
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
                                        for (var device : devices) {
                                            scope.fork(
                                                    () -> {
                                                        while (running
                                                                && !Thread.currentThread()
                                                                        .isInterrupted()) {
                                                            try {
                                                                var reading =
                                                                        device.generateReading();
                                                                readingConsumer.accept(reading);
                                                                Thread.sleep(
                                                                        device.getIntervalMillis());
                                                            } catch (InterruptedException e) {
                                                                Thread.currentThread().interrupt();
                                                                break;
                                                            } catch (Exception e) {
                                                                // Prevent one failing sensor from
                                                                // stopping the simulation
                                                                LOGGER.log(
                                                                        Level.WARNING,
                                                                        "Error in sensor simulator ''{0}'': {1}",
                                                                        device.getId(),
                                                                        e.getMessage());
                                                            }
                                                        }
                                                        return null;
                                                    });
                                        }

                                        // Block the manager thread by joining the scope.
                                        // The manager thread will block here until interrupted when
                                        // stop() is called,
                                        // or until all sensor tasks exit on their own.
                                        scope.join();

                                    } catch (InterruptedException e) {
                                        // Manager thread was interrupted.
                                        // try-with-resources automatically closes the scope,
                                        // sending interrupts to all sensor tasks.
                                        Thread.currentThread().interrupt();
                                    } catch (Exception e) {
                                        LOGGER.log(
                                                Level.ERROR,
                                                "Sensor network manager encountered error: "
                                                        + e.getMessage(),
                                                e);
                                    } finally {
                                        running = false;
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
}
