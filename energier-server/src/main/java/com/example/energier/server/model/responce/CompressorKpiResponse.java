package com.example.energier.server.model.responce;

import lombok.*;

import java.util.List;

/** Compressed-air KPI for the Compressors workspace, independent of electricity KPIs. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CompressorKpiResponse {
    private String unit;
    private CompressorKpiValueResponse main;
    private List<CompressorKpiValueResponse> categories;
    private List<String> warnings;
}
