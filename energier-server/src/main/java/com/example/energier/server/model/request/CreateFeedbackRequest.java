package com.example.energier.server.model.request;


import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateFeedbackRequest {
    @Size(max = 64)
    private String type;
    @Size(max = 200)
    private String title;
    @Size(max = 2000)
    private String description;
    @Email
    @Size(max = 254)
    private String email;
    @Min(1)
    @Max(5)
    private Integer rating;
    @PositiveOrZero
    private Long timestamp;
    @Size(max = 512)
    private String userAgent;
    @Size(max = 2048)
    private String url;
}
