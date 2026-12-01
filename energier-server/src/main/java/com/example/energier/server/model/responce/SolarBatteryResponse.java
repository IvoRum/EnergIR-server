package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SolarBatteryResponse {
    private Integer id;
    private boolean archived;
    private String name;
    private String description;
    private String location;
    private String manufacturer;
    private String model;
    /** Energy capacity in kWh. */
    private double capacity;
    /** Energy currently stored, in kWh. */
    private double currentCharge;
    /** Charge level 0–100. */
    private double stateOfCharge;
    private String unit;
    /** charging | discharging | idle | offline */
    private String status;
    private String installDate;
    /** Human readable, e.g. "5 min ago" or "No updates". */
    private String lastUpdated;
    /** Solar arrays connected to this battery. */
    private List<Integer> arrayIds;
    private List<String> arrayNames;
    private Instant createdOn;
}
