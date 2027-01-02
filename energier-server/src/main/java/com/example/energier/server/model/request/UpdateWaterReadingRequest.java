package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Edits one stored water reading. Send the fields you want to change. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateWaterReadingRequest {
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double value;
    @Size(max = 32)
    private String unit;
    @Size(max = 32)
    private String date;
    @Size(max = 32)
    private String time;
}
