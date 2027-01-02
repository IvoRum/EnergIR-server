package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.CreateUtilityCostRequest;
import com.example.energier.server.model.request.SetUtilityCostHeatValueRequest;
import com.example.energier.server.model.request.UpdateUtilityCostRequest;
import com.example.energier.server.model.responce.UtilityCostResponse;
import com.example.energier.server.model.responce.UtilityCostUnitsResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.UtilityCostService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Monthly electricity / water / gas costs. All operations are scoped to the
 * authenticated user's company; the company id is resolved server-side.
 */
@RestController
@RequestMapping("/api/v1/utility-costs")
@RequiredArgsConstructor
public class UtilityCostController {

    private final UtilityCostService utilityCostService;
    private final CompanyService companyService;

    @GetMapping
    public ResponseEntity<List<UtilityCostResponse>> getAll(
            Authentication authentication,
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "year", required = false) Integer year
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(utilityCostService.getAll(companyId, type, year));
    }

    @GetMapping("/units")
    public ResponseEntity<UtilityCostUnitsResponse> getUnits(Authentication authentication) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(utilityCostService.getUnits(companyId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<UtilityCostResponse> getById(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(utilityCostService.getById(companyId, id));
    }

    @PostMapping
    public ResponseEntity<UtilityCostResponse> create(
            Authentication authentication,
            @Valid @RequestBody CreateUtilityCostRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(utilityCostService.create(companyId, request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<UtilityCostResponse> update(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody UpdateUtilityCostRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(utilityCostService.update(companyId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        utilityCostService.delete(companyId, id);
        return ResponseEntity.noContent().build();
    }

    /** Creates or replaces the heat value of a gas month. */
    @PutMapping("/{id}/heat-value")
    public ResponseEntity<UtilityCostResponse> setHeatValue(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody SetUtilityCostHeatValueRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(utilityCostService.setHeatValue(companyId, id, request.getHeatValue()));
    }

    /** Deletes the heat value but keeps the gas cost record. */
    @DeleteMapping("/{id}/heat-value")
    public ResponseEntity<UtilityCostResponse> clearHeatValue(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(utilityCostService.clearHeatValue(companyId, id));
    }
}
