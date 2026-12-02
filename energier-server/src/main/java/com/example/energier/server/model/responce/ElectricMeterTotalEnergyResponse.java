package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Total energy for the company.
 *
 * <p>The root fields are the <b>latest usage snapshot</b> (the card value):
 * when a main meter exists its latest usage is used, with its coefficient
 * applied; otherwise the latest usage of every active meter is summed.</p>
 *
 * <p>The {@link #monthly} section keeps the calendar-month calculation:
 * daily totals under the same main-meter rule, summed and multiplied by the
 * electricity unit price.</p>
 *
 * <p>The {@link #period} section returns the same daily breakdown for an
 * explicit {@code [from, to)} range instead of a calendar month.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ElectricMeterTotalEnergyResponse {

    /** {@code main} when a main meter supplied the snapshot, {@code sum} otherwise. */
    private String source;

    /** The main meter id, or null when the snapshot is a sum. */
    private Integer meterId;

    /** How many meters contributed a latest reading. */
    private int meterCount;

    /** Coefficient applied to the main meter's usage, or null for a sum. */
    private Double coefficient;

    /** Timestamp of the most recent contributing reading, or null. */
    private Instant lastReadingOn;

    /** Latest usage snapshot in watts, with coefficients applied. */
    private ElectricMeterEnergyUsageResponse usage;

    /** Latest active import (tariff 1 + tariff 2) in watts. */
    private double totalActiveImport;

    /** Latest active import converted to kWh. */
    private double totalKwh;

    /** Unit used for the kWh values. Always {@code kWh}. */
    private String unit;

    /** Calendar-month totals and cost, or null when not computed. */
    private Monthly monthly;

    /** Totals for an explicit {@code [from, to)} range, or null when none was requested. */
    private Period period;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Period {
        /** Inclusive start of the range. */
        private Instant from;
        /** Exclusive end of the range. */
        private Instant to;
        /** How many meters contributed readings in the range. */
        private int meterCount;
        /** Timestamp of the most recent contributing reading in the range, or null. */
        private Instant lastReadingOn;
        /** One entry per calendar day covered by the range (days without readings are zero). */
        private List<DailyEnergy> daily;
        /** Sum of the daily usage snapshots, in watts. */
        private ElectricMeterEnergyUsageResponse usage;
        /** Range active import (tariff 1 + tariff 2) in watts. */
        private double totalActiveImport;
        /** Range active import converted to kWh. */
        private double totalKwh;
    }

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Monthly {
        private int year;
        /** 1 (January) .. 12 (December). */
        private int month;
        /** How many meters contributed readings in the month. */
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
        /** Electricity price per kWh for the month, or null when none is configured. */
        private BigDecimal unitPrice;
        /** {@code totalKwh × unitPrice}, or null when no price is configured. */
        private BigDecimal cost;
    }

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
