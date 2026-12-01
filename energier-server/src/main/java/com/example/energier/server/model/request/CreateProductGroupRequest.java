package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateProductGroupRequest {
    private String name;
    private String description;
    private String color;
    /** NONE, MKP or UHT — optional ISO 50001 production bucket. */
    private String kpiGroup;
}
