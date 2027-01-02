package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.KpiTargetRequest;
import com.example.energier.server.model.responce.KpiTargetHistoryResponse;
import com.example.energier.server.model.responce.KpiTargetResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.KpiTargetService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Per-company, per-month targets for the fixed metrics
 * (WATER, GAS, ELECTRICITY, COMPRESSED_AIR) and their append-only history.
 *
 * <p>Client-defined KPI category targets live under
 * {@code /api/v1/kpis/categories/{id}/targets}.</p>
 */
@RestController
@RequestMapping("/api/v1/kpis/targets")
@RequiredArgsConstructor
public class KpiTargetController {

    private final KpiTargetService targetService;
    private final CompanyService companyService;

    /** Returns the three fixed metrics for all months, merging saved rows with defaults. */
    @GetMapping
    public ResponseEntity<List<KpiTargetResponse>> getTargets(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        int effectiveYear = year == null ? LocalDate.now().getYear() : year;
        return ResponseEntity.ok(targetService.getTargets(companyId, effectiveYear));
    }

    /** Bulk upsert: send one or more {code, year, month, target, unit, reason} cells. */
    @PutMapping
    public ResponseEntity<List<KpiTargetResponse>> upsert(
            Authentication authentication,
            @Valid @RequestBody List<KpiTargetRequest> requests
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(targetService.upsertAll(companyId, requests, authentication.getName()));
    }

    /** Creates explicit rows for every category and month using the ISO defaults. */
    @PostMapping("/defaults")
    public ResponseEntity<List<KpiTargetResponse>> seedDefaults(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        int effectiveYear = year == null ? LocalDate.now().getYear() : year;
        return ResponseEntity.ok(targetService.seedDefaults(companyId, effectiveYear));
    }

    /** Append-only change history. All filters are optional; newest first. */
    @GetMapping("/history")
    public ResponseEntity<List<KpiTargetHistoryResponse>> getHistory(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month,
            @RequestParam(name = "code", required = false) String code
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(targetService.getHistory(companyId, year, month, code));
    }
}
