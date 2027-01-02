package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A manually entered dashboard reading for an electric meter. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateMeterReadingRequest {
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double value;
    /** kWh | MWh | Wh — converted to kWh on the server. */
    @Size(max = 32)
    private String unit;
    private Instant createdOn;
}
