package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** One month in a KPI series. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiMonthlyResponse {
    private int month;
    private KpiPeriodValueResponse value;
}
