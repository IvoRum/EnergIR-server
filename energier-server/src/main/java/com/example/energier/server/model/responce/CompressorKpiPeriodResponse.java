package com.example.energier.server.model.responce;

import lombok.*;

/** One month or YTD compressed-air KPI period. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompressorKpiPeriodResponse {
    private double airM3;
    /** Electricity from the selected meter in the same period. */
    private double energyKwh;
    /** Main KPI: energyKwh / airM3; null without energy data or positive air output. */
    private Double intensityKwhPerM3;
    /** Monthly intensity target in kWh/m3. */
    private Double target;
    private Double deviation;
    private Double deviationPercent;
    /** NO_COMPRESSORS, NO_DATA, NO_TARGET, UNDER_TARGET, OVER_TARGET or ON_TARGET. */
    private String status;
}
