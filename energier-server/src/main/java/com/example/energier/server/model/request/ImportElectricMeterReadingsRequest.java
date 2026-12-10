package com.example.energier.server.model.request;

import lombok.Data;

import java.util.List;

/** Absolute Markeli counter snapshots; never the manual "usage since last reading" delta. */
@Data
public class ImportElectricMeterReadingsRequest {
    private String fileName;
    private List<Row> readings;

    @Data
    public static class Row {
        private String meterName;
        /** Sofia wall-clock, yyyy-MM-dd'T'HH:mm:ss.SSSSSS. */
        private String timestamp;
        /** Counters in Wh, exactly as the partner report stores them. */
        private Double activeImport;
        private Double activeExport;
        private Double reactiveImport;
        private Double reactiveExport;
        private Double apparent;
        private String sourceSheet;
        private Integer sourceRow;
    }
}
