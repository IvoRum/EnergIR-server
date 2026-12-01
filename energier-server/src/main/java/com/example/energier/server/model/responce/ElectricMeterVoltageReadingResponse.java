package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One voltage sample, returned without scaling or rounding. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ElectricMeterVoltageReadingResponse {
    private Long id;
    private Integer meterId;
    private double voltageL1;
    private double voltageL2;
    private double voltageL3;
    /** Always {@code V}; the values are not converted. */
    private String unit;
    private Instant createdOn;
}
