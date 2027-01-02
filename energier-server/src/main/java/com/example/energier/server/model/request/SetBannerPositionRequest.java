package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Adjusts the focal point of a banner. Send one or both axes; omitted axes
 * keep their current value. Values are percentages from 0 to 100.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SetBannerPositionRequest {
    @DecimalMin("0.0")
    @DecimalMax("100.0")
    private Double positionX;
    @DecimalMin("0.0")
    @DecimalMax("100.0")
    private Double positionY;
}
