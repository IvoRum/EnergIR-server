package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Usage (current reading minus previous reading) for one electric meter
 * reading. Every value is in watts, like the reading counters; the UI divides
 * by 1000 to show kWh.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ElectricMeterEnergyUsageResponse {
    private double totalActiveEnergyImportTariff1;
    private double totalActiveEnergyImportTariff2;
    private double totalActiveEnergyExportTariff1;
    private double totalActiveEnergyExportTariff2;
    private double totalReactiveEnergyImportTariff1;
    private double totalReactiveEnergyImportTariff2;
    private double totalReactiveEnergyExportTariff1;
    private double totalReactiveEnergyExportTariff2;
    private double totalApparentEnergyTariff1;
    private double totalApparentEnergyTariff2;
}
