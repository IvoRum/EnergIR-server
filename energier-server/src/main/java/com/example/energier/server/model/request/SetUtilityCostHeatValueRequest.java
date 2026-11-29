package com.example.energier.server.model.request;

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
    private Double heatValue;
}
