package com.example.energier.server.controller;

import com.example.energier.server.model.responce.EnergyKpiResponse;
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
     * Full KPI response: Water, Gas, total Electricity, the seven electric
     * category roll-ups, and one row per electric meter that has a KPI category.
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

    /** Convenience view of just the per-meter electric breakdown. */
    @GetMapping("/electricity/meters")
    public ResponseEntity<List<KpiValueResponse>> getElectricityMeters(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(kpiService.getEnergyKpis(companyId, year, month).getElectricityMeters());
    }
}
