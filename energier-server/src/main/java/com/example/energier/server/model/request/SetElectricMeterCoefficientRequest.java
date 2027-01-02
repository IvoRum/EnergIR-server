package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Sets or replaces an electric meter's usage coefficient. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SetElectricMeterCoefficientRequest {
    /** Multiplier applied to the usage; must be greater than zero. */
    @DecimalMin("0.000001")
    @DecimalMax("1000000.0")
    private Double coefficient;
}
