package com.example.energier.server.controller;

import com.example.energier.server.model.request.KpiTargetRequest;
import com.example.energier.server.model.responce.KpiTargetResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.KpiTargetService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Per-company, per-category, per-month KPI targets. */
@RestController
@RequestMapping("/api/v1/kpis/targets")
@RequiredArgsConstructor
public class KpiTargetController {

    private final KpiTargetService targetService;
    private final CompanyService companyService;

    /** Returns all categories and months, merging saved rows with ISO defaults. */
    @GetMapping
    public ResponseEntity<List<KpiTargetResponse>> getTargets(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        int effectiveYear = year == null ? LocalDate.now().getYear() : year;
        return ResponseEntity.ok(targetService.getTargets(companyId, effectiveYear));
    }

    /** Bulk upsert: send one or more {code, year, month, target, unit} cells. */
    @PutMapping
    public ResponseEntity<List<KpiTargetResponse>> upsert(
            Authentication authentication,
            @RequestBody List<KpiTargetRequest> requests
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(targetService.upsertAll(companyId, requests));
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
}
