package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CompanyResponse {
    private Integer id;
    private String name;
    private String code;
    /** Relative URL of the company home-page banner image, or null when it has none. */
    private String bannerUrl;
    /** Focal point of the banner image (0–100 %), or null without a banner. */
    private Double bannerPositionX;
    private Double bannerPositionY;
    private Instant createdOn;
}
