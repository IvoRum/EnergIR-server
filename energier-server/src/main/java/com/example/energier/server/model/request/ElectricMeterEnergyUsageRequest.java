package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Usage values supplied when correcting a reading. Every field mirrors the
 * reading counter of the same name; the server validates that each value is
 * {@code max(0, current - previous)}.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ElectricMeterEnergyUsageRequest {
    private Double totalActiveEnergyImportTariff1;
    private Double totalActiveEnergyImportTariff2;
    private Double totalActiveEnergyExportTariff1;
    private Double totalActiveEnergyExportTariff2;
    private Double totalReactiveEnergyImportTariff1;
    private Double totalReactiveEnergyImportTariff2;
    private Double totalReactiveEnergyExportTariff1;
    private Double totalReactiveEnergyExportTariff2;
    private Double totalApparentEnergyTariff1;
    private Double totalApparentEnergyTariff2;
}
