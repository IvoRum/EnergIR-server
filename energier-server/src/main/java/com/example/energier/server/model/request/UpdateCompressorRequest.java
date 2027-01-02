package com.example.energier.server.model.request;



import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.example.energier.server.config.PublicIdDeserializers;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateCompressorRequest {
    @Size(max = 200)
    private String name;
    @Size(max = 2000)
    private String description;
    /** Send 0 (or omit) to detach the meter; null keeps the current one. */
    @Positive
    @JsonDeserialize(using = PublicIdDeserializers.IntId.class)
    private Integer electricMeterId;
}
