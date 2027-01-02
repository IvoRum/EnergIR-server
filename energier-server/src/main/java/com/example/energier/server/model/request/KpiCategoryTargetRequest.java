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

/** One target cell for a client-defined KPI category. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiCategoryTargetRequest {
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
    @Size(max = 32)
    private String unit;
    @Size(max = 500)
    private String reason;
}
