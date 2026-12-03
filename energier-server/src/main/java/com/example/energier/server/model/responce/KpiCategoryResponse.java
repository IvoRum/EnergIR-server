package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/** Client-defined KPI category with its meter and production-group assignments. */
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
    private boolean compressorKpiEnabled;
    private List<Integer> meterIds;
    private List<String> meterNames;
    private List<Integer> productionGroupIds;
    private List<String> productionGroupNames;
    private List<Integer> compressorIds;
    private List<String> compressorNames;
    private Integer compressorKpiElectricMeterId;
    private String compressorKpiElectricMeterName;
    private Instant createdOn;
    private Instant updatedOn;
}
