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
public class BannerResponse {
    private Integer id;
    /** Null when this is the company home-page banner. */
    private Integer productId;
    /** Relative URL of the raw image: {@code /api/v1/banners/{id}/image}. */
    private String url;
    private String contentType;
    private String fileName;
    private long size;
    /** Focal point percentages used for CSS object-position. */
    private Double positionX;
    private Double positionY;
    /** HORIZONTAL or VERTICAL. */
    private String orientation;
    private Instant createdOn;
    private Instant updatedOn;
}
