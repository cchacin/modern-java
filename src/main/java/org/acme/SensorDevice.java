package org.acme;

import java.time.Instant;
import java.util.Random;

public final class SensorDevice {
    private final String id;
    private final SensorType type;
    private final long intervalMillis;
    private final double baseValue;
    private final double noiseRange;
    private final double anomalyChance;
    private final Random random = new Random();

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
        if (type == null) {
            throw new IllegalArgumentException("Sensor type cannot be null");
        }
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

    /**
     * Generates a new sensor reading. Realistic simulation with standard noise and occasional
     * anomalies based on the configured anomalyChance.
     */
    public SensorReading generateReading() {
        double value;
        boolean triggerAnomaly = random.nextDouble() < anomalyChance;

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
            double noise = random.nextGaussian() * noiseRange;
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
