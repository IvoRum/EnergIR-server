package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.CreateKpiCategoryRequest;
import com.example.energier.server.model.request.KpiCategoryTargetRequest;
import com.example.energier.server.model.request.UpdateKpiCategoryRequest;
import com.example.energier.server.model.responce.KpiCategoryResponse;
import com.example.energier.server.model.responce.KpiCategoryTargetHistoryResponse;
import com.example.energier.server.model.responce.KpiCategoryTargetResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.KpiCategoryService;
import com.example.energier.server.service.KpiCategoryTargetService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/** Client-defined KPI categories, their meters, production groups and targets. */
@RestController
@RequestMapping("/api/v1/kpis/categories")
@RequiredArgsConstructor
public class KpiCategoryController {

    private final KpiCategoryService categoryService;
    private final KpiCategoryTargetService targetService;
    private final CompanyService companyService;

    @GetMapping
    public ResponseEntity<List<KpiCategoryResponse>> getAll(
            Authentication authentication,
            @RequestParam(name = "kind", required = false) String kind) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(categoryService.getAll(companyId, kind));
    }

    @PostMapping
    public ResponseEntity<KpiCategoryResponse> create(
            Authentication authentication,
            @Valid @RequestBody CreateKpiCategoryRequest request) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(categoryService.create(companyId, request, authentication.getName()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<KpiCategoryResponse> getById(
            Authentication authentication,
            @PathVariable Long id) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(categoryService.getById(companyId, id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<KpiCategoryResponse> update(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody UpdateKpiCategoryRequest request) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(categoryService.update(companyId, id, request, authentication.getName()));
    }

    /** Archive a category; its targets and history are kept. */
    @PutMapping("/{id}/archive")
    public ResponseEntity<Void> archive(
            Authentication authentication,
            @PathVariable Long id) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        categoryService.archive(companyId, id);
        return ResponseEntity.noContent().build();
    }

    /** Soft delete a category; it remains visible in the deleted tab. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            Authentication authentication,
            @PathVariable Long id) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        categoryService.delete(companyId, id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/restore")
    public ResponseEntity<Void> restore(
            Authentication authentication,
            @PathVariable Long id) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        categoryService.restore(companyId, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/targets")
    public ResponseEntity<List<KpiCategoryTargetResponse>> getTargets(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam(name = "year", required = false) Integer year) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        int effectiveYear = year == null ? LocalDate.now().getYear() : year;
        return ResponseEntity.ok(targetService.getTargets(companyId, id, effectiveYear));
    }

    @PutMapping("/{id}/targets")
    public ResponseEntity<List<KpiCategoryTargetResponse>> upsertTargets(
            Authentication authentication,
            @PathVariable Long id,
            @Valid @RequestBody List<KpiCategoryTargetRequest> requests) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(
                targetService.upsertAll(companyId, id, requests, authentication.getName()));
    }

    @GetMapping("/{id}/targets/history")
    public ResponseEntity<List<KpiCategoryTargetHistoryResponse>> getTargetHistory(
            Authentication authentication,
            @PathVariable Long id,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(targetService.getHistory(companyId, id, year, month));
    }
}
