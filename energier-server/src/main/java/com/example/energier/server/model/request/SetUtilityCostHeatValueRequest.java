package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Sets the calorific (heat) value of a gas cost month. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SetUtilityCostHeatValueRequest {
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double heatValue;
}
