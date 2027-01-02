package com.example.energier.server.model.request;



import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.example.energier.server.config.PublicIdDeserializers;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Edits a solar panel. Send the fields you want to change. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateSolarPanelRequest {
    @Size(max = 200)
    private String name;
    @Size(max = 2000)
    private String description;
    @Size(max = 200)
    private String location;
    @Positive
    @JsonDeserialize(using = PublicIdDeserializers.IntId.class)
    private Integer groupId;
    @Size(max = 32)
    private String unit;
    @Size(max = 32)
    private String status;
    @Size(max = 100)
    private String manufacturer;
    /** yyyy-MM-dd */
    @Size(max = 32)
    private String installDate;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double capacity;
    @DecimalMin("0.0")
    @DecimalMax("100.0")
    private Double efficiency;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double currentOutput;
}
