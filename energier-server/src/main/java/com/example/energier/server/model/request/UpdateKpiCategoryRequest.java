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
    private List<Integer> meterIds;
    private List<Integer> productionGroupIds;
}
