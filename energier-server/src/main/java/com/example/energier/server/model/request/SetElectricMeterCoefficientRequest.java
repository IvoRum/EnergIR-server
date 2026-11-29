package com.example.energier.server.model.request;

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
    private Double coefficient;
}
