package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Creates a solar battery and optionally connects it to solar arrays. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateSolarBatteryRequest {
    private String name;
    private String description;
    private String location;
    private String manufacturer;
    private String model;
    /** Usable capacity in kWh. */
    private Double capacity;
    /** Energy currently stored, in kWh. */
    private Double currentCharge;
    /** Charge level 0–100; omitted means it is derived from currentCharge / capacity. */
    private Double stateOfCharge;
    /** charging | discharging | idle | offline */
    private String status;
    /** yyyy-MM-dd */
    private String installDate;
    /** Solar array (panel) ids this battery is connected to. */
    private List<Integer> arrayIds;
}
