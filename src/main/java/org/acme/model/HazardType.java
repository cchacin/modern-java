package org.acme.model;

public enum HazardType {
    ELECTRICAL_FIRE_RISK("Electrical Fire Risk"),
    VENTILATION_EMERGENCY("Ventilation Emergency"),
    GRID_OVERLOAD("Grid Overload Hazard");

    private final String displayName;

    HazardType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
