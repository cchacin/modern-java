package org.acme;

import java.util.Optional;

public final class AnomalyDetector {

    private AnomalyDetector() {}

    /**
     * Inspects a sensor reading against its historical rolling average to detect anomalies. Uses
     * Java Pattern Matching for switch and record deconstruction.
     *
     * @param reading the sensor reading to check
     * @param rollingAverage the moving average of the sensor's values
     * @return an Optional containing an Alert if an anomaly is detected, or empty otherwise
     */
    public static Optional<Alert> detect(SensorReading reading, double rollingAverage) {
        return switch (reading) {
            // Temperature anomalies
            case SensorReading r when r.type() == SensorType.TEMPERATURE && r.value() > 40.0 ->
                    Optional.of(
                            new Alert(
                                    r.sensorId(),
                                    r.type(),
                                    "Critical high temperature: %.1f%s"
                                            .formatted(r.value(), r.type().getUnit()),
                                    r.timestamp()));
            case SensorReading r when r.type() == SensorType.TEMPERATURE && r.value() < 5.0 ->
                    Optional.of(
                            new Alert(
                                    r.sensorId(),
                                    r.type(),
                                    "Critical low temperature: %.1f%s"
                                            .formatted(r.value(), r.type().getUnit()),
                                    r.timestamp()));
            case SensorReading r
                    when r.type() == SensorType.TEMPERATURE
                            && rollingAverage > 0.0
                            && Math.abs(r.value() - rollingAverage) > 5.0 ->
                    Optional.of(
                            new Alert(
                                    r.sensorId(),
                                    r.type(),
                                    "Sudden temperature shift: %.1f%s (rolling avg: %.1f%s)"
                                            .formatted(
                                                    r.value(),
                                                    r.type().getUnit(),
                                                    rollingAverage,
                                                    r.type().getUnit()),
                                    r.timestamp()));

            // Humidity anomalies
            case SensorReading r
                    when r.type() == SensorType.HUMIDITY
                            && (r.value() < 15.0 || r.value() > 85.0) ->
                    Optional.of(
                            new Alert(
                                    r.sensorId(),
                                    r.type(),
                                    "Out-of-bound humidity: %.1f%s (safe range: 15-85%%)"
                                            .formatted(r.value(), r.type().getUnit()),
                                    r.timestamp()));

            // Air Quality anomalies
            case SensorReading r when r.type() == SensorType.AIR_QUALITY && r.value() > 100.0 ->
                    Optional.of(
                            new Alert(
                                    r.sensorId(),
                                    r.type(),
                                    "Poor air quality: %.0f AQI (Unhealthy)".formatted(r.value()),
                                    r.timestamp()));

            // Power Consumption anomalies
            case SensorReading r
                    when r.type() == SensorType.POWER_CONSUMPTION && r.value() > 3000.0 ->
                    Optional.of(
                            new Alert(
                                    r.sensorId(),
                                    r.type(),
                                    "Critical power surge/overload: %.0f%s"
                                            .formatted(r.value(), r.type().getUnit()),
                                    r.timestamp()));
            case SensorReading r
                    when r.type() == SensorType.POWER_CONSUMPTION
                            && rollingAverage > 0.0
                            && r.value() > rollingAverage * 2.0 ->
                    Optional.of(
                            new Alert(
                                    r.sensorId(),
                                    r.type(),
                                    "Sudden power consumption spike: %.0f%s (double the rolling avg of %.0f%s)"
                                            .formatted(
                                                    r.value(),
                                                    r.type().getUnit(),
                                                    rollingAverage,
                                                    r.type().getUnit()),
                                    r.timestamp()));

            default -> Optional.empty();
        };
    }
}
