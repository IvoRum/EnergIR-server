package com.example.energier.server.model.request;




import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.example.energier.server.config.PublicIdDeserializers;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class CompressorKpiCategoryRequest {
    @Size(max = 200)
    private String name;
    /** Optional stable slug; generated from the name when omitted. */
    @Size(max = 64)
    private String code;
    /** Optional; defaults to m3. */
    @Size(max = 32)
    private String unit;
    /** Categories show their KPI when true. */
    private Boolean enabled;
    @Size(max = 1000)
    @Valid
    @JsonDeserialize(contentUsing = PublicIdDeserializers.IntId.class)
    private List<@Positive Integer> compressorIds;
    private Boolean archived;
}
