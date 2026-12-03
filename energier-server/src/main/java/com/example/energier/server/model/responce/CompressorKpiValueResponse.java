package com.example.energier.server.model.responce;

import lombok.*;

import java.util.List;

/** Main compressed-air KPI or one compressor KPI category. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompressorKpiValueResponse {
    private String code;
    private String name;
    private Long categoryId;
    private String unit;
    private int compressorCount;
    /** Stored selection; null means "use the company's main meter". */
    private Integer selectedMeterId;
    /** Resolved meter id and name (the main meter when selectedMeterId is null). */
    private Integer electricMeterId;
    private String electricMeterName;
    private boolean usingMainMeter;
    private List<Integer> compressorIds;
    private List<String> compressorNames;
    private CompressorKpiPeriodResponse month;
    private CompressorKpiPeriodResponse ytd;
    private List<Monthly> monthly;
    private List<String> warnings;

    @Data
    @AllArgsConstructor
    public static class Monthly {
        private int month;
        private CompressorKpiPeriodResponse value;
    }
}
