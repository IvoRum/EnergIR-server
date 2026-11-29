package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ProductResponse {
    private Integer id;
    private String name;
    private String description;
    private Integer groupId;
    private String unit;
    private double totalProduced;
    private double dailyAverage;
    /** yyyy-MM-dd */
    private boolean archived;
    /** Relative URL of the product banner image, or null when it has none. */
    private String bannerUrl;
    /** Focal point of the banner image (0–100 %), or null without a banner. */
    private Double bannerPositionX;
    private Double bannerPositionY;
    private String createdAt;
    /** ISO-8601 */
    private String lastUpdated;
    private List<ProductionRecordResponse> productionData;
}
