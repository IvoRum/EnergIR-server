package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One KPI target cell. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiTargetResponse {
    /** Null when this is only the fallback default, not a stored row. */
    private Long id;
    private String code;
    private String name;
    private int year;
    private int month;
    private double target;
    private String unit;
    /** False when the value comes from the default rather than a saved row. */
    private boolean explicit;

    /** Audit metadata for the stored row (null/default for fallback rows). */
    private String updatedBy;
    private Instant updatedAt;
    private Instant lastChangedAt;
    private String lastChangedBy;
    private long changeCount;
}
