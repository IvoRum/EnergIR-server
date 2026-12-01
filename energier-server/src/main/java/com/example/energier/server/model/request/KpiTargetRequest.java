package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One KPI target cell in a bulk upsert. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiTargetRequest {
    /** WATER, GAS, ELECTRICITY or one of the ELECTRICITY_* meter codes. */
    private String code;
    private Integer year;
    /** 1..12 */
    private Integer month;
    private Double target;
    /** Optional; defaults to the category's unit. */
    private String unit;
    /** Recommended when changing an already-set target; recorded in history. */
    private String reason;
}
