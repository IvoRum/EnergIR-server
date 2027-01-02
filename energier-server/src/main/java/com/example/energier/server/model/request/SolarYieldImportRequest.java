package com.example.energier.server.model.request;


import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import java.util.List;

/** Parsed rows from the supported inverter XLSX report, confirmed by the user. */
@Data
public class SolarYieldImportRequest {
    @Size(max = 32)
    private String date;
    @Size(max = 255)
    private String fileName;
    @Size(max = 1000)
    @Valid
    private List<Row> rows;

    @Data
    public static class Row {
        @Size(max = 255)
        private String deviceName;
        @DecimalMin("0.0")
        @DecimalMax("1.0E15")
        private Double yieldKwh;
        @Positive
        private Integer sourceRow;
    }
}
