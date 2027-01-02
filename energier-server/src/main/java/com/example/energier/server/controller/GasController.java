package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.CreateGasGroupRequest;
import com.example.energier.server.model.request.CreateGasMeterRequest;
import com.example.energier.server.model.request.CreateGasReadingRequest;
import com.example.energier.server.model.request.UpdateGasGroupRequest;
import com.example.energier.server.model.request.UpdateGasMeterRequest;
import com.example.energier.server.model.request.UpdateGasReadingRequest;
import com.example.energier.server.model.responce.GasGroupResponse;
import com.example.energier.server.model.responce.GasMeterResponse;
import com.example.energier.server.model.responce.GasTotalEnergyResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.GasService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Gas module, scoped to the authenticated user's company. */
@RestController
@RequestMapping("/api/v1/gas")
@RequiredArgsConstructor
public class GasController {

    private final GasService gasService;
    private final CompanyService companyService;

    @GetMapping
    public ResponseEntity<List<GasMeterResponse>> getAll(
            Authentication authentication,
            @RequestParam(name = "archived", defaultValue = "false") boolean archived
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.getAll(companyId, archived));
    }

    @GetMapping("/groups")
    public ResponseEntity<List<GasGroupResponse>> getGroups(Authentication authentication) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.getGroups(companyId));
    }

    @PostMapping("/groups")
    public ResponseEntity<GasGroupResponse> createGroup(
            Authentication authentication,
            @Valid @RequestBody CreateGasGroupRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(gasService.createGroup(companyId, request));
    }

    @DeleteMapping("/groups/{id}")
    public ResponseEntity<Void> deleteGroup(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        gasService.deleteGroup(companyId, id);
        return ResponseEntity.noContent().build();
    }

    /**
     * Monthly gas total in MWh (m³ × heat value ÷ 1000) plus the last seven
     * days, and the monthly cost (MWh × gas unit price).
     */
    @GetMapping("/total-energy")
    public ResponseEntity<GasTotalEnergyResponse> getTotalEnergy(
            Authentication authentication,
            @RequestParam(name = "year", required = false) Integer year,
            @RequestParam(name = "month", required = false) Integer month
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.getTotalEnergy(companyId, year, month));
    }

    @GetMapping("/{id}")
    public ResponseEntity<GasMeterResponse> getById(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.getById(companyId, id));
    }

    @PostMapping
    public ResponseEntity<GasMeterResponse> create(
            Authentication authentication,
            @Valid @RequestBody CreateGasMeterRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(gasService.create(companyId, request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<GasMeterResponse> update(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody UpdateGasMeterRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.update(companyId, id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        gasService.delete(companyId, id);
        return ResponseEntity.noContent().build();
    }

    /** Soft delete: keeps the meter and its readings, hides it from the active list. */
    @PutMapping("/{id}/archive")
    public ResponseEntity<GasMeterResponse> archive(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.setArchived(companyId, id, true));
    }

    @PutMapping("/{id}/unarchive")
    public ResponseEntity<GasMeterResponse> unarchive(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.setArchived(companyId, id, false));
    }

    @PostMapping("/{id}/data")
    public ResponseEntity<GasMeterResponse> addReading(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody CreateGasReadingRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.addReading(companyId, id, request));
    }

    @DeleteMapping("/{id}/data/{readingId}")
    public ResponseEntity<Void> deleteReading(
            Authentication authentication,
            @PathVariable Integer id,
            @PathVariable Long readingId
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        gasService.deleteReading(companyId, id, readingId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/data/{readingId}")
    public ResponseEntity<GasMeterResponse> updateReading(
            Authentication authentication,
            @PathVariable Integer id,
            @PathVariable Long readingId,
            @Valid @RequestBody UpdateGasReadingRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.updateReading(companyId, id, readingId, request));
    }

    @PutMapping("/groups/{id}")
    public ResponseEntity<GasGroupResponse> updateGroup(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody UpdateGasGroupRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(gasService.updateGroup(companyId, id, request));
    }
}
