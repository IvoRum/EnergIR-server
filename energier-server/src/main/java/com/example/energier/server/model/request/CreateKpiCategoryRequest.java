package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Create a client-defined electricity or gas KPI category. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateKpiCategoryRequest {
    private String name;
    /** Optional stable slug; generated from the name when omitted. */
    private String code;
    /** Optional; defaults to kWh/kg. */
    private String unit;
    /** ELECTRICITY (default) or GAS. */
    private String kind;
    /** Electric meters for an ELECTRICITY category. */
    private List<Integer> meterIds;
    /** Gas meters for a GAS category. */
    private List<Integer> gasMeterIds;
    private String gasSource;
    private Double gasCoefficient;
    private List<Integer> gasGroupIds;
    /** Optional. Empty means total production. */
    private List<Integer> productionGroupIds;
}
