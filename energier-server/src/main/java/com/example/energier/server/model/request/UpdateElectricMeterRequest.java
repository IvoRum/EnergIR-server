package com.example.energier.server.model.request;


import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateElectricMeterRequest {
    @Size(max = 200)
    private String name;
    private Integer address;
    @Size(max = 100)
    private String manufacturer;
    @Size(max = 100)
    private String model;
    private Boolean active;
    private Boolean main;
}
