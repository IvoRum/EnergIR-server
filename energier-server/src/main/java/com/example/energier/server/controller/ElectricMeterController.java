package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.CreateElectricMeterRequest;
import com.example.energier.server.model.request.SetElectricMeterCoefficientRequest;
import com.example.energier.server.model.request.UpdateElectricMeterRequest;
import com.example.energier.server.model.responce.ElectricMeterResponse;
import com.example.energier.server.model.responce.ElectricMeterTotalEnergyResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.ElectricMeterService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

/**
 * All meter operations are scoped to a verified membership of the authenticated
 * user. X-Company-Code selects the company; its ID and access are resolved server-side.
 */
@RestController
@RequestMapping("/api/v1/meters")
@RequiredArgsConstructor
public class ElectricMeterController {

    private final ElectricMeterService electricMeterService;
    private final CompanyService companyService;

    @GetMapping
    public ResponseEntity<List<ElectricMeterResponse>> getAll(
            Authentication authentication,
            @RequestParam(name = "archived", defaultValue = "false") boolean archived
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(electricMeterService.getAll(companyId, archived));
    }

    /**
     * Total energy card: the latest usage of the main meter when one exists
     * (with its coefficient), otherwise the sum of every active meter's latest
     * usage. The response also carries the requested month's totals and cost.
     * When {@code from} and {@code to} are given, an additional {@code period}
     * block returns the same totals for that {@code [from, to)} range, which is
     * what the System Overview period selector uses.
     */
    @GetMapping("/total-energy")
    public ResponseEntity<ElectricMeterTotalEnergyResponse> getTotalEnergy(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month,
            @RequestParam(name = "from", required = false) Instant from,
            @RequestParam(name = "to", required = false) Instant to
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(electricMeterService.getTotalEnergy(companyId, year, month, from, to));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ElectricMeterResponse> getById(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(electricMeterService.getById(companyId, id));
    }

    @PostMapping
    public ResponseEntity<ElectricMeterResponse> create(
            Authentication authentication,
            @Valid @RequestBody CreateElectricMeterRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(electricMeterService.create(companyId, request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ElectricMeterResponse> update(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody UpdateElectricMeterRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(electricMeterService.update(companyId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        electricMeterService.delete(companyId, id);
        return ResponseEntity.noContent().build();
    }

    /** Adds the meter's usage coefficient (usage × coefficient is returned to the client). */
    @PostMapping("/{id}/coefficient")
    public ResponseEntity<ElectricMeterResponse> addCoefficient(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody SetElectricMeterCoefficientRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(electricMeterService.setCoefficient(companyId, id, request.getCoefficient()));
    }

    /** Edits an existing usage coefficient. */
    @PutMapping("/{id}/coefficient")
    public ResponseEntity<ElectricMeterResponse> updateCoefficient(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody SetElectricMeterCoefficientRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(electricMeterService.setCoefficient(companyId, id, request.getCoefficient()));
    }

    /** Removes the coefficient; usage is then returned unchanged. */
    @DeleteMapping("/{id}/coefficient")
    public ResponseEntity<ElectricMeterResponse> clearCoefficient(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(electricMeterService.clearCoefficient(companyId, id));
    }

    /** Soft delete: keeps the meter and its readings, hides it from the active list. */
    @PutMapping("/{id}/archive")
    public ResponseEntity<ElectricMeterResponse> archive(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(electricMeterService.setArchived(companyId, id, true));
    }

    @PutMapping("/{id}/unarchive")
    public ResponseEntity<ElectricMeterResponse> unarchive(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(electricMeterService.setArchived(companyId, id, false));
    }
}
