package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One target cell for a client-defined KPI category. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiCategoryTargetRequest {
    private Integer year;
    /** 1..12 */
    private Integer month;
    private Double target;
    private String unit;
    private String reason;
}
