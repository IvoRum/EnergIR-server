package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/** Energy, production and KPI values for one period (a month or YTD). */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiPeriodValueResponse {
    private double energy;
    private String energyUnit;
    private double productionKg;
    /** Raw production quantities by their product unit, e.g. kilograms, liters, pieces. */
    private Map<String, Double> productionByUnit;
    /** False when non-kg production units were excluded from productionKg. */
    private boolean productionComplete;
    private Double actual;
    private Double target;
    private Double deviation;
    private Double deviationPercent;
    /** UNDER_TARGET, OVER_TARGET, ON_TARGET, NO_TARGET, NO_PRODUCTION, NO_DATA, INCOMPLETE_PRODUCTION. */
    private String status;
}
