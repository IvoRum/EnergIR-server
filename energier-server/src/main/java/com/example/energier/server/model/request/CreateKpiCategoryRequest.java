package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Create a client-defined KPI category and assign electric meters to it. */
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
    private List<Integer> meterIds;
    /** Optional. Empty means total production. */
    private List<Integer> productionGroupIds;
}
