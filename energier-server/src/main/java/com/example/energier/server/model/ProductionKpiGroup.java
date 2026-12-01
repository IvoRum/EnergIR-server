package com.example.energier.server.model;

import java.util.Locale;

/**
 * Optional KPI tag on a product group. The ISO 50001 sheet uses two narrower
 * production denominators in addition to total production:
 *
 * <ul>
 *   <li>MKP: KM ишлеме + KM Маркели + Сметана</li>
 *   <li>UHT: UHT ишлеме + UHT</li>
 * </ul>
 */
public enum ProductionKpiGroup {
    NONE,
    MKP,
    UHT;

    public static ProductionKpiGroup from(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        if ("NONE".equals(normalized)) {
            return null;
        }
        for (ProductionKpiGroup group : values()) {
            if (group.name().equals(normalized)) {
                return group;
            }
        }
        throw new IllegalArgumentException("Unknown production KPI group: " + value);
    }
}
