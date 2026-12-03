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
    /** energyKwh / airM3; null when no meter or no air output. */
    private Double intensityKwhPerM3;
    private Double target;
    private Double deviation;
    private Double deviationPercent;
    /** NO_COMPRESSORS, NO_DATA, NO_TARGET, BELOW_TARGET or ON_TARGET. */
    private String status;
}
