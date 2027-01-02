package com.example.energier.server.model.request;



import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.example.energier.server.config.PublicIdDeserializers;
import jakarta.validation.constraints.Positive;
import lombok.Data;

/** Null meterId selects the company's main electric meter. */
@Data
public class CompressorKpiMeterRequest {
    @Positive
    @JsonDeserialize(using = PublicIdDeserializers.IntId.class)
    private Integer meterId;
}
