package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** One KPI row: a top-level metric, a category roll-up, or one electric meter. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiValueResponse {
    private String code;
    private String name;
    /** Client-defined category id; null for the fixed Water/Gas/Electricity rows. */
    private Long categoryId;
    /** Null for top-level and category rows. */
    private Integer meterId;
    /** Null for top-level and category rows. */
    private String meterName;
    /** Number of meters contributing to this row; 1 for a per-meter row. */
    private Integer meterCount;
    /** kWh/kg or m3/kg. */
    private String unit;
    /** Selected month. */
    private KpiPeriodValueResponse month;
    /** January through the selected month. */
    private KpiPeriodValueResponse ytd;
    /** January through December; months without data have NO_DATA. */
    private List<KpiMonthlyResponse> monthly;
    private List<String> warnings;
}
