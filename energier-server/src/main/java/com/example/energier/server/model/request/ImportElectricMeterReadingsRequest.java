package com.example.energier.server.model.request;


import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** Absolute Markeli counter snapshots; never the manual "usage since last reading" delta. */
@Data
public class ImportElectricMeterReadingsRequest {
    @Size(max = 255)
    private String fileName;
    @Size(max = 1000)
    @Valid
    private List<Row> readings;

    @Data
    public static class Row {
        @Size(max = 255)
        private String meterName;
        /** Sofia wall-clock, yyyy-MM-dd'T'HH:mm:ss.SSSSSS. */
        @Size(max = 64)
        private String timestamp;
        /** Counters in Wh, exactly as the partner report stores them. */
        @DecimalMin("0.0")
        @DecimalMax("1.0E15")
        private Double activeImport;
        @DecimalMin("0.0")
        @DecimalMax("1.0E15")
        private Double activeExport;
        @DecimalMin("0.0")
        @DecimalMax("1.0E15")
        private Double reactiveImport;
        @DecimalMin("0.0")
        @DecimalMax("1.0E15")
        private Double reactiveExport;
        @DecimalMin("0.0")
        @DecimalMax("1.0E15")
        private Double apparent;
        @Size(max = 128)
        private String sourceSheet;
        @Positive
        private Integer sourceRow;
    }
}
