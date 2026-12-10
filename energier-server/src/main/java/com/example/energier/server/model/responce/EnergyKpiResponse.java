package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Energy KPIs for a company: Water, Gas and Electricity, plus the electric
 * per-meter breakdown and the per-category roll-up.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class EnergyKpiResponse {
    private int year;
    private int month;
    private Instant monthFrom;
    private Instant monthTo;
    private Instant ytdFrom;
    private Instant ytdTo;

    private KpiValueResponse water;
    private KpiValueResponse gas;
    private KpiValueResponse electricity;

    /** One row per client-defined electric KPI category. */
    private List<KpiValueResponse> electricityCategories;
    /** One row per assigned electric meter inside its client-defined category. */
    private List<KpiValueResponse> electricityMeters;
    /** One row per client-defined gas KPI category. */
    private List<KpiValueResponse> gasCategories;

    private List<String> warnings;
}
