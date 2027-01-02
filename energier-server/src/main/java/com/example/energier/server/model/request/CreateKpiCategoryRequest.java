package com.example.energier.server.model.request;




import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.example.energier.server.config.PublicIdDeserializers;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Create a client-defined electricity or gas KPI category. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateKpiCategoryRequest {
    @Size(max = 200)
    private String name;
    /** Optional stable slug; generated from the name when omitted. */
    @Size(max = 64)
    private String code;
    /** Optional; defaults to kWh/kg. */
    @Size(max = 32)
    private String unit;
    /** ELECTRICITY (default) or GAS. */
    @Size(max = 32)
    private String kind;
    /** Electric meters for an ELECTRICITY category. */
    @Size(max = 1000)
    @Valid
    @JsonDeserialize(contentUsing = PublicIdDeserializers.IntId.class)
    private List<@Positive Integer> meterIds;
    /** Gas meters for a GAS category. */
    @Size(max = 1000)
    @Valid
    @JsonDeserialize(contentUsing = PublicIdDeserializers.IntId.class)
    private List<@Positive Integer> gasMeterIds;
    @Size(max = 32)
    private String gasSource;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double gasCoefficient;
    @Size(max = 1000)
    @Valid
    @JsonDeserialize(contentUsing = PublicIdDeserializers.IntId.class)
    private List<@Positive Integer> gasGroupIds;
    /** Optional. Empty means total production. */
    @Size(max = 1000)
    @Valid
    @JsonDeserialize(contentUsing = PublicIdDeserializers.IntId.class)
    private List<@Positive Integer> productionGroupIds;
}
