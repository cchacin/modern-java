package org.acme.analysis;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.acme.model.AlertSeverity;
import org.acme.model.CompoundHazard;
import org.acme.model.HazardType;
import org.acme.model.Result;
import org.acme.model.SensorReading;
import org.acme.model.SensorType;

public final class HazardEngine {

    private HazardEngine() {}

    /**
     * Correlates recent sensor readings across the network to evaluate compound multi-sensor
     * hazards, returning a functional Result monad.
     */
    public static Result<CompoundHazard, String> evaluateResult(
            List<SensorReading> recentReadings) {
        return evaluate(recentReadings)
                .<Result<CompoundHazard, String>>map(Result::success)
                .orElseGet(
                        () -> Result.failure("System nominal: No compound hazard conditions met"));
    }

    /**
     * Correlates recent sensor readings across the network to detect compound multi-sensor hazards.
     * Uses Stream queries and pattern matching on sensor types and values.
     */
    public static Optional<CompoundHazard> evaluate(List<SensorReading> recentReadings) {
        if (recentReadings == null || recentReadings.isEmpty()) {
            return Optional.empty();
        }

        var now = Instant.now();

        var maxTemp =
                recentReadings.stream()
                        .filter(r -> r.type() == SensorType.TEMPERATURE)
                        .mapToDouble(SensorReading::value)
                        .max()
                        .orElse(0.0);

        var maxPower =
                recentReadings.stream()
                        .filter(r -> r.type() == SensorType.POWER_CONSUMPTION)
                        .mapToDouble(SensorReading::value)
                        .max()
                        .orElse(0.0);

        var maxAqi =
                recentReadings.stream()
                        .filter(r -> r.type() == SensorType.AIR_QUALITY)
                        .mapToDouble(SensorReading::value)
                        .max()
                        .orElse(0.0);

        var maxHumidity =
                recentReadings.stream()
                        .filter(r -> r.type() == SensorType.HUMIDITY)
                        .mapToDouble(SensorReading::value)
                        .max()
                        .orElse(0.0);

        // 1. Electrical Fire Risk: High Temperature (> 38°C) + High Power (> 2500W) + Elevated AQI
        // (> 70)
        if (maxTemp > 38.0 && maxPower > 2500.0 && maxAqi > 70.0) {
            return Optional.of(
                    new CompoundHazard(
                            "hazard-fire-risk",
                            HazardType.ELECTRICAL_FIRE_RISK,
                            AlertSeverity.EMERGENCY,
                            "🔥 CRITICAL: Combined high temp (%.1f°C), power surge (%.0fW), and smoke/AQI (%.0f)"
                                    .formatted(maxTemp, maxPower, maxAqi),
                            now));
        }

        // 2. Ventilation Emergency: High Humidity (> 75%) + Poor Air Quality (> 95 AQI)
        if (maxHumidity > 75.0 && maxAqi > 95.0) {
            return Optional.of(
                    new CompoundHazard(
                            "hazard-ventilation",
                            HazardType.VENTILATION_EMERGENCY,
                            AlertSeverity.CRITICAL,
                            "💨 WARNING: High humidity (%.1f%%) and poor air quality (%.0f AQI) detected - Ventilation required"
                                    .formatted(maxHumidity, maxAqi),
                            now));
        }

        // 3. Grid Overload Hazard: Severe Power Overload (> 3200W) + Rising Temp (> 35°C)
        if (maxPower > 3200.0 && maxTemp > 35.0) {
            return Optional.of(
                    new CompoundHazard(
                            "hazard-grid-overload",
                            HazardType.GRID_OVERLOAD,
                            AlertSeverity.CRITICAL,
                            "⚡ WARNING: Main grid overload (%.0fW) accompanied by temperature elevation (%.1f°C)"
                                    .formatted(maxPower, maxTemp),
                            now));
        }

        return Optional.empty();
    }
}
