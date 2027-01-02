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

/** Partial update for a solar battery; omitted fields keep their value. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateSolarBatteryRequest {
    @Size(max = 200)
    private String name;
    @Size(max = 2000)
    private String description;
    @Size(max = 200)
    private String location;
    @Size(max = 100)
    private String manufacturer;
    @Size(max = 100)
    private String model;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double capacity;
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double currentCharge;
    @DecimalMin("0.0")
    @DecimalMax("100.0")
    private Double stateOfCharge;
    @Size(max = 32)
    private String status;
    /** yyyy-MM-dd */
    @Size(max = 32)
    private String installDate;
    /** Replaces the connected arrays; send an empty list to disconnect all. */
    @Size(max = 1000)
    @Valid
    @JsonDeserialize(contentUsing = PublicIdDeserializers.IntId.class)
    private List<@Positive Integer> arrayIds;
}
