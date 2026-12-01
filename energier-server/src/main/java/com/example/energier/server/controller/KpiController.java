package com.example.energier.server.controller;

import com.example.energier.server.model.responce.EnergyKpiResponse;
import com.example.energier.server.model.responce.KpiGroupResponse;
import com.example.energier.server.model.responce.KpiValueResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.KpiService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** ISO 50001-style Water, Gas and Electricity KPIs, scoped to the caller's company. */
@RestController
@RequestMapping("/api/v1/kpis")
@RequiredArgsConstructor
public class KpiController {

    private final KpiService kpiService;
    private final CompanyService companyService;

    /**
     * Full KPI response: Water, Gas, total Electricity, and the client-defined
     * electric categories with their assigned meters.
     */
    @GetMapping("/energy")
    public ResponseEntity<EnergyKpiResponse> getEnergy(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(kpiService.getEnergyKpis(companyId, year, month));
    }

    /** Convenience view of the per-meter rows inside client-defined categories. */
    @GetMapping("/electricity/meters")
    public ResponseEntity<List<KpiValueResponse>> getElectricityMeters(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(kpiService.getEnergyKpis(companyId, year, month).getElectricityMeters());
    }

    /**
     * KPI for every ELECTRIC group, including descendant groups, with meters
     * deduplicated. One request drives every group card in the UI.
     */
    @GetMapping("/electricity/groups")
    public ResponseEntity<List<KpiGroupResponse>> getElectricityGroups(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(kpiService.getElectricGroupKpis(companyId, year, month, null));
    }

    /** KPI for one ELECTRIC group (same row as the batch endpoint). */
    @GetMapping("/electricity/groups/{groupId}")
    public ResponseEntity<KpiGroupResponse> getElectricityGroup(
            Authentication authentication,
            @PathVariable Integer groupId,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        List<KpiGroupResponse> rows = kpiService.getElectricGroupKpis(companyId, year, month, groupId);
        if (rows.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(rows.get(0));
    }
}
