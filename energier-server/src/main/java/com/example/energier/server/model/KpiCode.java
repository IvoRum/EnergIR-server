package com.example.energier.server.model;

import java.util.Locale;

/**
 * KPI codes used by the ISO 50001 energy dashboard.
 *
 * <p>{@code WATER}, {@code GAS} and {@code ELECTRICITY} are the company-level
 * metrics. The remaining codes are assigned to individual electric meters by
 * the client; the code decides which production denominator and target apply.</p>
 */
public enum KpiCode {

    WATER("Water", "m3/kg", 0.0047, Denominator.TOTAL),
    GAS("Gas", "m3/kg", 0.05621135469364811, Denominator.TOTAL),
    ELECTRICITY("Electricity", "kWh/kg", 0.24, Denominator.TOTAL),

    ELECTRICITY_MKP("Electricity - MKP", "kWh/kg", 0.13936410411062536, Denominator.MKP),
    ELECTRICITY_UHT("Electricity - UHT", "kWh/kg", 0.09832340248261807, Denominator.UHT),
    ELECTRICITY_PRIEMNO("Electricity - Priemno", "kWh/kg", 0.0, Denominator.TOTAL),
    ELECTRICITY_ICE_WATER("Electricity - Ice water", "kWh/kg", 0.07179778305181535, Denominator.TOTAL),
    ELECTRICITY_COLD_ROOMS("Electricity - Cold rooms", "kWh/kg", 0.044935613151201204, Denominator.MKP),
    ELECTRICITY_COMPRESSORS("Electricity - Compressors", "kWh/kg", 0.055966608238847367, Denominator.TOTAL),
    ELECTRICITY_OTHER("Electricity - Other", "kWh/kg", 0.0, Denominator.TOTAL);

    public enum Denominator {
        TOTAL,
        MKP,
        UHT
    }

    private final String displayName;
    private final String unit;
    private final double defaultTarget;
    private final Denominator denominator;

    KpiCode(String displayName, String unit, double defaultTarget, Denominator denominator) {
        this.displayName = displayName;
        this.unit = unit;
        this.defaultTarget = defaultTarget;
        this.denominator = denominator;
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

    public Denominator getDenominator() {
        return denominator;
    }

    /** A zero default target means the category has no target in the workbook. */
    public boolean hasDefaultTarget() {
        return defaultTarget > 0;
    }

    public boolean isTopLevel() {
        return this == WATER || this == GAS || this == ELECTRICITY;
    }

    /** True for the seven codes a client can assign to an electric meter. */
    public boolean isElectricMeterCategory() {
        return name().startsWith("ELECTRICITY_");
    }

    public String getEnergyUnit() {
        return this == WATER || this == GAS ? "m3" : "kWh";
    }

    /** Case-insensitive lookup used by request DTOs. */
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
        throw new IllegalArgumentException("Unknown KPI code: " + value);
    }
}
