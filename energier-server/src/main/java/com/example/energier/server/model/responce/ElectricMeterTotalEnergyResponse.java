package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * Total electric usage for a company, following the main-meter rule:
 * when a main meter exists its latest usage is the total; otherwise the latest
 * usage of every active meter is summed.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ElectricMeterTotalEnergyResponse {

    /** The main meter id, or null when the total is the sum of all meters. */
    private Integer meterId;

    /** {@code main} when a main meter supplied the total, {@code sum} otherwise. */
    private String source;

    /** How many meters contributed to the total. */
    private int meterCount;

    /** Timestamp of the most recent contributing reading, or null when none has data. */
    private Instant lastReadingOn;

    /** Summed usage in watts (multiply by the coefficient where configured). */
    private ElectricMeterEnergyUsageResponse usage;
}
