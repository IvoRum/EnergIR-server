package com.example.energier.server.model.request;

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
    private Double positionX;
    private Double positionY;
}
