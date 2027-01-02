package com.example.energier.server.model.request;


import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Edits one stored electric energy reading. Every counter is optional: fields
 * left null keep their stored value, which matters because the counters are
 * cumulative totals rather than deltas.
 *
 * <p>For every counter that is edited, the matching value in {@link #usage} is
 * required and must equal {@code max(0, new reading - previous reading)}.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateElectricMeterEnergyReadingRequest {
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
    private Instant createdOn;

    /** Usage values that accompany the edited counters. */
    @Valid
    private ElectricMeterEnergyUsageRequest usage;
}
