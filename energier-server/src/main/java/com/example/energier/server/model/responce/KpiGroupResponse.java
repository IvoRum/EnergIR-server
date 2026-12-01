package com.example.energier.server.model.responce;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * KPI for one electric group tree node, including its descendant groups.
 *
 * <p>{@code categories} is always the breakdown. When the group's meters all
 * share one KPI category the top-level actual/target/status mirror that row;
 * mixed groups leave the top-level KPI empty and report MIXED_CATEGORIES.</p>
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class KpiGroupResponse {
    private Integer groupId;
    private String groupName;
    private Integer memberCount;
    private double totalEnergyKwh;
    private double totalProductionKg;
    private Double actual;
    private Double target;
    private Double deviation;
    private Double deviationPercent;
    private String status;
    private String unit;
    private List<KpiValueResponse> categories;
    private List<String> warnings;
}
