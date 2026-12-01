package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Partial update for a solar battery; omitted fields keep their value. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateSolarBatteryRequest {
    private String name;
    private String description;
    private String location;
    private String manufacturer;
    private String model;
    private Double capacity;
    private Double currentCharge;
    private Double stateOfCharge;
    private String status;
    /** yyyy-MM-dd */
    private String installDate;
    /** Replaces the connected arrays; send an empty list to disconnect all. */
    private List<Integer> arrayIds;
}
