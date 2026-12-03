package com.example.energier.server.model.request;

import lombok.Data;

/** Null meterId selects the company's main electric meter. */
@Data
public class CompressorKpiMeterRequest {
    private Integer meterId;
}
