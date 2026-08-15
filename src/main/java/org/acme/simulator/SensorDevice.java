package org.acme.simulator;

import java.time.Instant;
import java.util.Objects;
import java.util.random.RandomGenerator;
import org.acme.model.FaultType;
import org.acme.model.Result;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;

public class SensorDevice {
    private final String id;
    private final SensorType type;
    private final long intervalMillis;
    private final double baseValue;
    private final double noiseRange;
    private final double anomalyChance;
    private final RandomGenerator random = RandomGenerator.getDefault();
    private volatile FaultType pendingFault = FaultType.NONE;

    public SensorDevice(
            String id,
            SensorType type,
            long intervalMillis,
            double baseValue,
            double noiseRange,
            double anomalyChance) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Sensor ID cannot be null or blank");
        }
        Objects.requireNonNull(type, "Sensor type cannot be null");
        if (intervalMillis <= 0) {
            throw new IllegalArgumentException("Interval must be greater than 0");
        }

        this.id = id;
        this.type = type;
        this.intervalMillis = intervalMillis;
        this.baseValue = baseValue;
        this.noiseRange = noiseRange;
        this.anomalyChance = anomalyChance;
    }

    public void injectFault(FaultType fault) {
        this.pendingFault = Objects.requireNonNull(fault, "Fault type cannot be null");
    }

    /** Generates a new sensor reading wrapped in a functional Result monad. */
    public Result<SensorReading, String> generateReadingResult() {
        var reading = generateReading();
        if (reading.value() < 0.0) {
            return Result.failure("Simulated device failure for sensor: " + id);
        }
        return Result.success(reading);
    }

    /** Generates a new sensor reading directly. */
    public SensorReading generateReading() {
        var fault = pendingFault;
        if (fault != FaultType.NONE) {
            pendingFault = FaultType.NONE;
            return switch (fault) {
                case CRASH -> new SensorReading(id, type, -999.0, Instant.now());
                case TEMP_SPIKE ->
                        new SensorReading(id, SensorType.TEMPERATURE, 45.0, Instant.now());
                case POWER_SURGE ->
                        new SensorReading(id, SensorType.POWER_CONSUMPTION, 3600.0, Instant.now());
                case POOR_AQI ->
                        new SensorReading(id, SensorType.AIR_QUALITY, 150.0, Instant.now());
                case NONE, FIRE_HAZARD -> throw new IllegalStateException();
            };
        }

        double value;
        var triggerAnomaly = random.nextDouble() < anomalyChance;

        if (triggerAnomaly) {
            value =
                    switch (type) {
                        case TEMPERATURE -> 41.0 + random.nextDouble() * 8.0; // 41 to 49 °C
                        case HUMIDITY ->
                                random.nextBoolean()
                                        ? 5.0 + random.nextDouble() * 5.0
                                        : 86.0 + random.nextDouble() * 8.0; // 5-10% or 86-94%
                        case POWER_CONSUMPTION ->
                                3100.0 + random.nextDouble() * 900.0; // 3100 to 4000W
                        case AIR_QUALITY -> 101.0 + random.nextDouble() * 70.0; // 101 to 171 AQI
                    };
        } else {
            // Gaussian distribution around base value
            var noise = random.nextGaussian() * noiseRange;
            value = baseValue + noise;

            // Bounds check
            if (type == SensorType.HUMIDITY
                    || type == SensorType.AIR_QUALITY
                    || type == SensorType.POWER_CONSUMPTION) {
                value = Math.max(0.0, value);
            }
            if (type == SensorType.HUMIDITY) {
                value = Math.min(100.0, value);
            }
        }

        return new SensorReading(id, type, value, Instant.now());
    }

    public String getId() {
        return id;
    }

    public SensorType getType() {
        return type;
    }

    public long getIntervalMillis() {
        return intervalMillis;
    }
}
