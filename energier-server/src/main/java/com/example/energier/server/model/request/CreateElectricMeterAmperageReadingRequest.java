package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import com.fasterxml.jackson.annotation.JsonAlias;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import jakarta.validation.constraints.*;

import java.time.Instant;

/**
 * Amperage sample posted by the edge device for one electric meter.
 *
 * <p>Values are stored and returned exactly as received. L1/L2/L3 and
 * current aliases are accepted for convenience; the canonical field names are
 * amperageL1/2/3.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateElectricMeterAmperageReadingRequest {
    @NotBlank @Size(max = 255)
    @Size(max = 255)
    private String edgeId;
    @NotNull @Positive
    @Positive
    private Integer edgeMeterId;

    @JsonAlias({"l1", "amperage_l1", "currentL1", "current_l1"})
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double amperageL1;

    @JsonAlias({"l2", "amperage_l2", "currentL2", "current_l2"})
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double amperageL2;

    @JsonAlias({"l3", "amperage_l3", "currentL3", "current_l3"})
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double amperageL3;

    /** Reading timestamp; defaults to now when omitted. */
    private Instant createdOn;
}
