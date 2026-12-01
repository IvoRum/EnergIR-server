package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One change in a client-defined KPI category target's audit trail. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiCategoryTargetHistoryResponse {
    private Long id;
    private Long categoryId;
    private String categoryCode;
    private String categoryName;
    private int year;
    private int month;
    private Double oldValue;
    private Double newValue;
    private String oldUnit;
    private String newUnit;
    private String changeType;
    private String changedBy;
    private Instant changedAt;
    private String reason;
}
