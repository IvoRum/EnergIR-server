package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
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
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalActiveEnergyImportTariff1;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalActiveEnergyImportTariff2;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalActiveEnergyExportTariff1;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalActiveEnergyExportTariff2;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalReactiveEnergyImportTariff1;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalReactiveEnergyImportTariff2;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalReactiveEnergyExportTariff1;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalReactiveEnergyExportTariff2;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalApparentEnergyTariff1;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double totalApparentEnergyTariff2;
}
