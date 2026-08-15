package org.acme.simulator;

import java.lang.System.Logger.Level;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.StructuredTaskScope;
import java.util.function.Consumer;
import org.acme.model.FaultType;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;
import org.acme.util.TraceLogger;

public final class SensorNetworkSimulator {

    private static final TraceLogger LOGGER = TraceLogger.getLogger(SensorNetworkSimulator.class);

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
                        .start(this::runSimulationManager);
    }

    private void runSimulationManager() {
        try (var scope = StructuredTaskScope.open(StructuredTaskScope.Joiner.awaitAll())) {
            for (var device : devices) {
                scope.fork(() -> runDeviceSimulation(device));
            }
            scope.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOGGER.log(
                    Level.ERROR, "Sensor network manager encountered error: " + e.getMessage(), e);
        } finally {
            running = false;
        }
    }

    private Void runDeviceSimulation(SensorDevice device) {
        while (running && !Thread.currentThread().isInterrupted()) {
            try {
                device.generateReadingResult()
                        .onSuccess(readingConsumer)
                        .onFailure(
                                err ->
                                        LOGGER.log(
                                                Level.WARNING,
                                                "Error in sensor simulator ''{0}'': {1}",
                                                device.getId(),
                                                err));
                Thread.sleep(device.getIntervalMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception e) {
                // Prevent one failing sensor from stopping the simulation
                LOGGER.log(
                        Level.WARNING,
                        "Error in sensor simulator ''{0}'': {1}",
                        device.getId(),
                        e.getMessage());
            }
        }
        return null;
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

    public void injectFault(FaultType fault) {
        if (fault == null || fault == FaultType.NONE) {
            return;
        }
        if (fault == FaultType.FIRE_HAZARD) {
            devices.stream()
                    .filter(d -> d.getType() == SensorType.TEMPERATURE)
                    .findFirst()
                    .ifPresent(
                            d -> {
                                d.injectFault(FaultType.NONE);
                                readingConsumer.accept(
                                        new SensorReading(
                                                d.getId(),
                                                SensorType.TEMPERATURE,
                                                39.5,
                                                Instant.now()));
                            });
            devices.stream()
                    .filter(d -> d.getType() == SensorType.POWER_CONSUMPTION)
                    .findFirst()
                    .ifPresent(
                            d -> {
                                d.injectFault(FaultType.NONE);
                                readingConsumer.accept(
                                        new SensorReading(
                                                d.getId(),
                                                SensorType.POWER_CONSUMPTION,
                                                2800.0,
                                                Instant.now()));
                            });
            devices.stream()
                    .filter(d -> d.getType() == SensorType.AIR_QUALITY)
                    .findFirst()
                    .ifPresent(
                            d -> {
                                d.injectFault(FaultType.NONE);
                                readingConsumer.accept(
                                        new SensorReading(
                                                d.getId(),
                                                SensorType.AIR_QUALITY,
                                                85.0,
                                                Instant.now()));
                            });
            return;
        }
        var targetType =
                switch (fault) {
                    case TEMP_SPIKE, CRASH -> SensorType.TEMPERATURE;
                    case POWER_SURGE -> SensorType.POWER_CONSUMPTION;
                    case POOR_AQI -> SensorType.AIR_QUALITY;
                    case NONE, FIRE_HAZARD -> null;
                };
        if (targetType != null) {
            injectFault(targetType, fault);
        }
    }

    public void injectFault(SensorType sensorType, FaultType fault) {
        devices.stream()
                .filter(d -> d.getType() == sensorType)
                .findFirst()
                .ifPresent(
                        d -> {
                            d.injectFault(fault);
                            try {
                                var reading = d.generateReading();
                                readingConsumer.accept(reading);
                            } catch (Exception e) {
                                LOGGER.log(
                                        Level.WARNING,
                                        "Fault injection triggered error in sensor ''{0}'': {1}",
                                        d.getId(),
                                        e.getMessage());
                            }
                        });
    }
}
