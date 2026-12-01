package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One append-only KPI target change. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiTargetHistoryResponse {
    private Long id;
    private String code;
    private String name;
    private int year;
    private int month;
    private Double oldValue;
    private Double newValue;
    private String oldUnit;
    private String newUnit;
    /** CREATE | UPDATE | CLEAR | SEED */
    private String changeType;
    private String changedBy;
    private Instant changedAt;
    private String reason;
}
