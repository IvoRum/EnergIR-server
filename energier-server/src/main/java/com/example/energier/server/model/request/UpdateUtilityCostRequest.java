package com.example.energier.server.model.request;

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
    private String type;
    private Integer year;
    /** 1 (January) .. 12 (December). */
    private Integer month;
    /** Price per unit, e.g. 0.25 for 0.25 per kWh. */
    private BigDecimal unitPrice;
    /** One of the units returned by GET /api/v1/utility-costs/units. */
    private String unit;
    /** Gas only: calorific (heat) value for the month. */
    private Double heatValue;
}
