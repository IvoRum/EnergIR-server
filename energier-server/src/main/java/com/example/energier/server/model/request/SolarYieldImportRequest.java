package com.example.energier.server.model.request;

import lombok.Data;
import java.util.List;

/** Parsed rows from the supported inverter XLSX report, confirmed by the user. */
@Data
public class SolarYieldImportRequest {
    private String date;
    private String fileName;
    private List<Row> rows;

    @Data
    public static class Row {
        private String deviceName;
        private Double yieldKwh;
        private Integer sourceRow;
    }
}
