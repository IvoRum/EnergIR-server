package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/** Edits one monthly utility cost. Null fields keep their stored value. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateUtilityCostRequest {
    /** electricity | water | gas */
    @Size(max = 64)
    private String type;
    @Min(2000)
    @Max(2100)
    private Integer year;
    /** 1 (January) .. 12 (December). */
    @Min(1)
    @Max(12)
    private Integer month;
    /** Price per unit, e.g. 0.25 for 0.25 per kWh. */
    @DecimalMin("0.0")
    @Digits(integer = 12, fraction = 6)
    private BigDecimal unitPrice;
    /** One of the units returned by GET /api/v1/utility-costs/units. */
    @Size(max = 32)
    private String unit;
    /** Gas only: calorific (heat) value for the month. */
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double heatValue;
}
