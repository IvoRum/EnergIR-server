package com.example.energier.server.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Renames / restyles a product group. Send the fields you want to change. */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdateProductGroupRequest {
    private String name;
    private String description;
    private String color;
    /** NONE, MKP or UHT — optional ISO 50001 production bucket. */
    private String kpiGroup;
}
