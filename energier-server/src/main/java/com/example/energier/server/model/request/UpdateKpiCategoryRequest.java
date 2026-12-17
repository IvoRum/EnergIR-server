package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Update a client-defined KPI category. Null lists leave assignments unchanged. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateKpiCategoryRequest {
    private String name;
    private String unit;
    private Boolean archived;
    /** Electric meters; used for ELECTRICITY categories. */
    private List<Integer> meterIds;
    /** Gas meters; used for GAS categories. */
    private List<Integer> gasMeterIds;
    private String gasSource;
    private Double gasCoefficient;
    private List<Integer> gasGroupIds;
    private List<Integer> productionGroupIds;
}
