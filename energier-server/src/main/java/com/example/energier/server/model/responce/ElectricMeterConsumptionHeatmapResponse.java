package com.example.energier.server.model.responce;

import java.time.LocalDate;
import java.util.List;

/** Seven local calendar days. Null kWh means unobserved, not zero consumption. */
public record ElectricMeterConsumptionHeatmapResponse(
        Integer meterId,
        LocalDate weekStart,
        String timeZone,
        String unit,
        int excludedIntervals,
        List<Cell> cells) {
    public record Cell(LocalDate date, int hour, Double kwh, double coveragePercent, boolean estimated) {}
}
