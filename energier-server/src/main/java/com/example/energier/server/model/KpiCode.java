package com.example.energier.server.model;

import java.util.Locale;

/**
 * Fixed company-level KPI targets. Water/gas/electricity feed the main energy
 * KPI; compressed air is used only by the Compressors workspace. Electric
 * breakdowns are not hardcoded: clients create their own {@code kpi_category}
 * rows and assign electric meters to them.
 */
public enum KpiCode {

    WATER("Water", "m3/kg", 0.0047),
    GAS("Gas", "m3/kg", 0.05621135469364811),
    ELECTRICITY("Electricity", "kWh/kg", 0.24),
    /** Air output in m3; no default target until the client sets one. */
    COMPRESSED_AIR("Compressed air", "m3", 0);

    private final String displayName;
    private final String unit;
    private final double defaultTarget;

    KpiCode(String displayName, String unit, double defaultTarget) {
        this.displayName = displayName;
        this.unit = unit;
        this.defaultTarget = defaultTarget;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getUnit() {
        return unit;
    }

    public double getDefaultTarget() {
        return defaultTarget;
    }

    public boolean hasDefaultTarget() {
        return defaultTarget > 0;
    }

    public String getEnergyUnit() {
        return this == WATER || this == GAS || this == COMPRESSED_AIR ? "m3" : "kWh";
    }

    public static KpiCode from(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        for (KpiCode code : values()) {
            if (code.name().equals(normalized)) {
                return code;
            }
        }
        throw new IllegalArgumentException("Unknown main KPI code: " + value);
    }
}
