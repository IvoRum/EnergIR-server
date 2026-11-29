package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Monthly electric usage for a company, following the main-meter rule:
 * when a main meter exists its daily usage is the daily total; otherwise the
 * daily total is the sum of every active meter.
 *
 * <p>The monthly total is the sum of the daily totals, and the cost is the
 * monthly total in kWh multiplied by the electricity unit price for that month.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ElectricMeterTotalEnergyResponse {

    private int year;

    /** 1 (January) .. 12 (December). */
    private int month;

    /** {@code main} when a main meter supplied the total, {@code sum} otherwise. */
    private String source;

    /** The main meter id, or null when the total is the sum of all meters. */
    private Integer meterId;

    /** How many meters contributed readings in this month. */
    private int meterCount;

    /** Timestamp of the most recent contributing reading in the month, or null. */
    private Instant lastReadingOn;

    /** One entry per calendar day of the month (days without readings are zero). */
    private List<DailyEnergy> daily;

    /** Sum of the daily usage snapshots, in watts. */
    private ElectricMeterEnergyUsageResponse usage;

    /** Monthly active import (tariff 1 + tariff 2) in watts. */
    private double totalActiveImport;

    /** Monthly active import converted to kWh. */
    private double totalKwh;

    /** Unit used for the cost calculation. Always {@code kWh}. */
    private String unit;

    /** Electricity price per kWh for the month, or null when none is configured. */
    private BigDecimal unitPrice;

    /** {@code totalKwh × unitPrice}, or null when no price is configured. */
    private BigDecimal cost;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class DailyEnergy {
        /** yyyy-MM-dd */
        private String date;
        /** Usage for the day in watts. */
        private ElectricMeterEnergyUsageResponse usage;
        /** Active import (tariff 1 + tariff 2) in watts. */
        private double totalActiveImport;
        /** Active import converted to kWh. */
        private double totalKwh;
    }
}
