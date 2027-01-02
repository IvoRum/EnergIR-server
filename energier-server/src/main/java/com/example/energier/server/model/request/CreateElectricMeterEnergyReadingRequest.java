package com.example.energier.server.model.request;


import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import jakarta.validation.constraints.*;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateElectricMeterEnergyReadingRequest {
    @NotBlank @Size(max = 255)
    @Size(max = 255)
    private String edgeId;
    @NotNull @Positive
    @Positive
    private Integer edgeMeterId;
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
    private Instant createdOn;
}
