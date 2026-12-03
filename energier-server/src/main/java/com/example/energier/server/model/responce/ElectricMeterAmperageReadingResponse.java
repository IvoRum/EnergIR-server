package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One amperage sample, returned without scaling or rounding. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ElectricMeterAmperageReadingResponse {
    private Long id;
    private Integer meterId;
    private double amperageL1;
    private double amperageL2;
    private double amperageL3;
    /** Always {@code A}; the values are not converted. */
    private String unit;
    private Instant createdOn;
}
