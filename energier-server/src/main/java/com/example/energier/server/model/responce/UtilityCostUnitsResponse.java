package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * The units a company can use for monthly utility prices. Electricity is
 * always kWh, gas is always MWh (cubic metres × heat value ÷ 1000), and water
 * comes from the units already configured on the company's meters.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UtilityCostUnitsResponse {
    private List<String> electricity;
    private List<String> water;
    private List<String> gas;
}
