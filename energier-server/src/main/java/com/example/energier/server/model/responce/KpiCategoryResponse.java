package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/** Client-defined KPI category with its electric/gas meter and production-group assignments. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiCategoryResponse {
    private Long id;
    private String code;
    private String name;
    private String unit;
    private String kind;
    private boolean archived;
    private boolean deleted;
    private boolean compressorKpiEnabled;
    /** Electric meters (ELECTRICITY categories). */
    private List<Integer> meterIds;
    private List<String> meterNames;
    /** Gas meters (GAS categories). */
    private List<Integer> gasMeterIds;
    private List<String> gasMeterNames;
    private String gasSource;
    private Double gasCoefficient;
    private List<Integer> gasGroupIds;
    private List<String> gasGroupNames;
    private List<Integer> productionGroupIds;
    private List<String> productionGroupNames;
    private List<Integer> compressorIds;
    private List<String> compressorNames;
    private Integer compressorKpiElectricMeterId;
    private String compressorKpiElectricMeterName;
    private Instant createdOn;
    private Instant updatedOn;
}
