package org.acme.model;

public enum SensorType {
    TEMPERATURE("°C"),
    HUMIDITY("%"),
    POWER_CONSUMPTION("W"),
    AIR_QUALITY("AQI");

    private final String unit;

    SensorType(String unit) {
        this.unit = unit;
    }

    public String getUnit() {
        return unit;
    }
}
