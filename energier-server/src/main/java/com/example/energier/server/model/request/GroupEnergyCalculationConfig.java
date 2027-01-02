package com.example.energier.server.model.request;

import com.example.energier.server.config.PublicIdDeserializers;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

/** A bounded declarative sum; no expressions, scripts or executable formulas. */
public record GroupEnergyCalculationConfig(
        Boolean enabled,
        @Size(max = 100) List<@Valid Term> terms
) {
    public enum Source { SOLAR_YIELD, ACTIVE_IMPORT, ACTIVE_EXPORT }
    public enum Operation { ADD, SUBTRACT }
    public record Term(
            @NotNull Source source,
            @JsonDeserialize(using = PublicIdDeserializers.IntId.class) @Positive Integer sourceId,
            @NotNull Operation operation
    ) {}
}
