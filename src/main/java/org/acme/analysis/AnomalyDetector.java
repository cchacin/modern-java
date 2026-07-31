package org.acme.analysis;

import java.util.Optional;
import org.acme.model.*;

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
            // Sensor hardware failure / crash
            case SensorReading(var sensorId, var type, var val, var timestamp) when val < 0.0 ->
                    Optional.of(
                            new Alert(
                                    sensorId,
                                    type,
                                    "💥 CRASH: Hardware offline / sensor fault detected",
                                    timestamp));

            // Temperature anomalies
            case SensorReading(var sensorId, var type, var val, var timestamp)
                    when type == SensorType.TEMPERATURE && val > 40.0 ->
                    Optional.of(
                            new Alert(
                                    sensorId,
                                    type,
                                    "Critical high temperature: %.1f%s"
                                            .formatted(val, type.getUnit()),
                                    timestamp));
            case SensorReading(var sensorId, var type, var val, var timestamp)
                    when type == SensorType.TEMPERATURE && val < 5.0 ->
                    Optional.of(
                            new Alert(
                                    sensorId,
                                    type,
                                    "Critical low temperature: %.1f%s"
                                            .formatted(val, type.getUnit()),
                                    timestamp));
            case SensorReading(var sensorId, var type, var val, var timestamp)
                    when type == SensorType.TEMPERATURE
                            && rollingAverage > 0.0
                            && Math.abs(val - rollingAverage) > 5.0 ->
                    Optional.of(
                            new Alert(
                                    sensorId,
                                    type,
                                    "Sudden temperature shift: %.1f%s (rolling avg: %.1f%s)"
                                            .formatted(
                                                    val,
                                                    type.getUnit(),
                                                    rollingAverage,
                                                    type.getUnit()),
                                    timestamp));

            // Humidity anomalies
            case SensorReading(var sensorId, var type, var val, var timestamp)
                    when type == SensorType.HUMIDITY && (val < 15.0 || val > 85.0) ->
                    Optional.of(
                            new Alert(
                                    sensorId,
                                    type,
                                    "Out-of-bound humidity: %.1f%s (safe range: 15-85%%)"
                                            .formatted(val, type.getUnit()),
                                    timestamp));

            // Air Quality anomalies
            case SensorReading(var sensorId, var type, var val, var timestamp)
                    when type == SensorType.AIR_QUALITY && val > 100.0 ->
                    Optional.of(
                            new Alert(
                                    sensorId,
                                    type,
                                    "Poor air quality: %.0f AQI (Unhealthy)".formatted(val),
                                    timestamp));

            // Power Consumption anomalies
            case SensorReading(var sensorId, var type, var val, var timestamp)
                    when type == SensorType.POWER_CONSUMPTION && val > 3000.0 ->
                    Optional.of(
                            new Alert(
                                    sensorId,
                                    type,
                                    "Critical power surge/overload: %.0f%s"
                                            .formatted(val, type.getUnit()),
                                    timestamp));
            case SensorReading(var sensorId, var type, var val, var timestamp)
                    when type == SensorType.POWER_CONSUMPTION
                            && rollingAverage > 0.0
                            && val > rollingAverage * 2.0 ->
                    Optional.of(
                            new Alert(
                                    sensorId,
                                    type,
                                    "Sudden power consumption spike: %.0f%s (double the rolling avg of %.0f%s)"
                                            .formatted(
                                                    val,
                                                    type.getUnit(),
                                                    rollingAverage,
                                                    type.getUnit()),
                                    timestamp));

            default -> Optional.empty();
        };
    }
}
