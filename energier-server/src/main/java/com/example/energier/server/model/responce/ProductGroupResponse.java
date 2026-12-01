package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ProductGroupResponse {
    private Integer id;
    private String name;
    private String description;
    private String color;
    /** NONE, MKP or UHT when the group participates in an ISO 50001 denominator. */
    private String kpiGroup;
}
