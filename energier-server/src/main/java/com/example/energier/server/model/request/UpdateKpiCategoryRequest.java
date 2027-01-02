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

/** Update a client-defined KPI category. Null lists leave assignments unchanged. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateKpiCategoryRequest {
    @Size(max = 200)
    private String name;
    @Size(max = 32)
    private String unit;
    private Boolean archived;
    /** Electric meters; used for ELECTRICITY categories. */
    @Size(max = 1000)
    @Valid
    @JsonDeserialize(contentUsing = PublicIdDeserializers.IntId.class)
    private List<@Positive Integer> meterIds;
    /** Gas meters; used for GAS categories. */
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
    @Size(max = 1000)
    @Valid
    @JsonDeserialize(contentUsing = PublicIdDeserializers.IntId.class)
    private List<@Positive Integer> productionGroupIds;
}
