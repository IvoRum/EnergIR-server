package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * Monthly gas energy and cost.
 *
 * <p>Gas readings are volumes (m³). The heat value is kWh/m³, so
 * {@code cubicMeters × heatValue} is kWh and is divided by 1000 for MWh.
 * Cost is the monthly MWh multiplied by that month's gas unit price.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GasTotalEnergyResponse {

    private int year;

    /** 1 (January) .. 12 (December). */
    private int month;

    /** Energy unit for the totals. Always {@code MWh}. */
    private String unit;

    /** Heat value used for the conversion, or null when no gas cost row is configured. */
    private Double heatValue;

    /** How many active meters contributed readings in the month. */
    private int meterCount;

    /** Total gas volume read in the month, in the meters' volume units. */
    private double monthlyTotalCubicMeters;

    /** {@code monthlyTotalCubicMeters × heatValue ÷ 1000}, or null without a heat value. */
    private Double monthlyTotalMwh;

    /** Last 7 days (oldest first) as MWh values; null entries have no heat value. */
    private List<Double> weeklyUsageMwh;

    /** Last 7 days (oldest first) as cubic meters, for the volume graph. */
    private List<Double> weeklyUsageCubicMeters;

    /** Last 7 days with dates and volumes, oldest first. */
    private List<WeeklyUsage> weekly;

    /** Gas price per MWh for the month, or null when none is configured. */
    private BigDecimal unitPrice;

    /** {@code monthlyTotalMwh × unitPrice}, or null without a price/heat value. */
    private BigDecimal cost;

    @Data
    @Builder
    @AllArgsConstructor
    @NoArgsConstructor
    public static class WeeklyUsage {
        /** yyyy-MM-dd */
        private String date;
        private double cubicMeters;
        /** {@code cubicMeters × heatValue ÷ 1000}, or null without a heat value. */
        private Double mwh;
    }
}
