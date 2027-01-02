package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.CreateSolarBatteryRequest;
import com.example.energier.server.model.request.UpdateSolarBatteryRequest;
import com.example.energier.server.model.responce.SolarBatteryResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.SolarBatteryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Solar batteries, scoped to the authenticated user's company.
 *
 * <p>A battery can be connected to many arrays. The array response carries its
 * batteries, which is how they appear in solar-group views.</p>
 */
@RestController
@RequestMapping("/api/v1/solar/batteries")
@RequiredArgsConstructor
public class SolarBatteryController {

    private final SolarBatteryService batteryService;
    private final CompanyService companyService;

    /** Optional arrayId narrows the list to batteries connected to one array. */
    @GetMapping
    public ResponseEntity<List<SolarBatteryResponse>> getAll(
            Authentication authentication,
            @RequestParam(name = "archived", defaultValue = "false") boolean archived,
            @RequestParam(name = "arrayId", required = false) Integer arrayId
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(batteryService.getAll(companyId, archived, arrayId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<SolarBatteryResponse> getById(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(batteryService.getById(companyId, id));
    }

    @PostMapping
    public ResponseEntity<SolarBatteryResponse> create(
            Authentication authentication,
            @Valid @RequestBody CreateSolarBatteryRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(batteryService.create(companyId, request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<SolarBatteryResponse> update(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody UpdateSolarBatteryRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(batteryService.update(companyId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        batteryService.delete(companyId, id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/archive")
    public ResponseEntity<SolarBatteryResponse> archive(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(batteryService.setArchived(companyId, id, true));
    }

    @PutMapping("/{id}/unarchive")
    public ResponseEntity<SolarBatteryResponse> unarchive(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(batteryService.setArchived(companyId, id, false));
    }

    /** Connect this battery to a solar array (panel); idempotent. */
    @PutMapping("/{id}/arrays/{panelId}")
    public ResponseEntity<SolarBatteryResponse> attachArray(
            Authentication authentication,
            @PathVariable Integer id,
            @PathVariable Integer panelId
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(batteryService.attachArray(companyId, id, panelId));
    }

    /** Disconnect this battery from a solar array (panel); idempotent. */
    @DeleteMapping("/{id}/arrays/{panelId}")
    public ResponseEntity<SolarBatteryResponse> detachArray(
            Authentication authentication,
            @PathVariable Integer id,
            @PathVariable Integer panelId
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(batteryService.detachArray(companyId, id, panelId));
    }
}
