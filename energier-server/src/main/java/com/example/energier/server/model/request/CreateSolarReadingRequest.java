package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateSolarReadingRequest {
    /** Power output at the recorded time, in the panel's unit. */
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double powerOutput;
    @Size(max = 32)
    private String unit;
    /** W/m² (optional). */
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double irradiance;
    /** yyyy-MM-dd */
    @Size(max = 32)
    private String date;
    /** HH:mm (optional) */
    @Size(max = 32)
    private String time;
}
