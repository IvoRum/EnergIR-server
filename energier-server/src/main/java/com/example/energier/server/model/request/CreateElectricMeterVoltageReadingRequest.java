package com.example.energier.server.model.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Voltage sample posted by the edge device for one electric meter.
 *
 * <p>Values are stored and returned exactly as received. L1/L2/L3 aliases are
 * accepted for convenience; the canonical field names are voltageL1/2/3.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateElectricMeterVoltageReadingRequest {
    private String edgeId;
    private Integer edgeMeterId;

    @JsonAlias({"l1", "voltage_l1"})
    private Double voltageL1;

    @JsonAlias({"l2", "voltage_l2"})
    private Double voltageL2;

    @JsonAlias({"l3", "voltage_l3"})
    private Double voltageL3;

    /** Reading timestamp; defaults to now when omitted. */
    private Instant createdOn;
}
