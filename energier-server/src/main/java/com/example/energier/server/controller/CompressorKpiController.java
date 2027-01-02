package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.CompressorKpiCategoryRequest;
import com.example.energier.server.model.request.CompressorKpiMeterRequest;
import com.example.energier.server.model.responce.CompressorKpiResponse;
import com.example.energier.server.model.responce.KpiCategoryResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.CompressorKpiService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Compressed-air KPIs in the Compressors workspace; separate from electricity KPIs. */
@RestController
@RequestMapping("/api/v1/compressor-kpis")
@RequiredArgsConstructor
public class CompressorKpiController {

    private final CompressorKpiService kpiService;
    private final CompanyService companyService;

    @GetMapping
    public ResponseEntity<CompressorKpiResponse> getKpis(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(kpiService.getKpis(companyId, year, month));
    }

    /** Null meterId selects the main electric meter. */
    @PutMapping("/electric-meter")
    public ResponseEntity<Void> setElectricMeter(
            Authentication authentication, @Valid @RequestBody CompressorKpiMeterRequest request) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        kpiService.setMainMeter(companyId, request);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/categories/{id}/electric-meter")
    public ResponseEntity<Void> setCategoryElectricMeter(
            Authentication authentication, @PathVariable Long id,
            @Valid @RequestBody CompressorKpiMeterRequest request) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        kpiService.setCategoryMeter(companyId, id, request);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/categories")
    public ResponseEntity<List<KpiCategoryResponse>> getCategories(Authentication authentication) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(kpiService.getCategories(companyId));
    }

    @PostMapping("/categories")
    public ResponseEntity<KpiCategoryResponse> createCategory(
            Authentication authentication, @Valid @RequestBody CompressorKpiCategoryRequest request) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(kpiService.createCategory(companyId, request, authentication.getName()));
    }

    @PutMapping("/categories/{id}")
    public ResponseEntity<KpiCategoryResponse> updateCategory(
            Authentication authentication, @PathVariable Long id,
            @Valid @RequestBody CompressorKpiCategoryRequest request) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(kpiService.updateCategory(companyId, id, request, authentication.getName()));
    }

    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Void> archiveCategory(
            Authentication authentication, @PathVariable Long id) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        kpiService.archiveCategory(companyId, id);
        return ResponseEntity.noContent().build();
    }
}
