package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One target cell for a client-defined KPI category. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiCategoryTargetResponse {
    private Long id;
    private Long categoryId;
    private String categoryCode;
    private String categoryName;
    private int year;
    private int month;
    private double target;
    private String unit;
    private boolean explicit;
    private String updatedBy;
    private Instant updatedAt;
    private Instant lastChangedAt;
    private String lastChangedBy;
    private long changeCount;
}
