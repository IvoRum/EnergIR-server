package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateGroupNodeRequest {
    private String name;
    private String description;
    private String color;
    /** GAS only; omitted means 1. Must be finite and greater than zero. */
    private Double gasCoefficient;
    /** null = root group. */
    private Integer parentId;
}
