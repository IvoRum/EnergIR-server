package com.example.energier.server.model.request;


import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Manual air-output entry: cubic metres on a date (back-dating allowed). */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateCompressorReadingRequest {
    @DecimalMin("0.0")
    @DecimalMax("1.0E15")
    private Double quantity;
    @Size(max = 32)
    private String date;
    @Size(max = 32)
    private String time;
}
