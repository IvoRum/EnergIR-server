package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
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
    @Size(max = 64)
    private String code;
    @Min(2000)
    @Max(2100)
    private Integer year;
    /** 1..12 */
    @Min(1)
    @Max(12)
    private Integer month;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double target;
    /** Optional; defaults to the category's unit. */
    @Size(max = 32)
    private String unit;
    /** Recommended when changing an already-set target; recorded in history. */
    @Size(max = 500)
    private String reason;
}
