package com.example.energier.server.model.request;

import lombok.Data;

import java.util.List;

@Data
public class CompressorKpiCategoryRequest {
    private String name;
    /** Optional stable slug; generated from the name when omitted. */
    private String code;
    /** Optional; defaults to m3. */
    private String unit;
    /** Categories show their KPI when true. */
    private Boolean enabled;
    private List<Integer> compressorIds;
    private Boolean archived;
}
