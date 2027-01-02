package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.GroupEnergyCalculationConfig;
import com.example.energier.server.model.responce.GroupEnergyCalculationResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.GroupEnergyCalculationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/groups/{id}/energy-calculation")
@RequiredArgsConstructor
public class GroupEnergyCalculationController {
    private final CompanyService companies;
    private final GroupEnergyCalculationService calculations;

    @GetMapping
    public ResponseEntity<GroupEnergyCalculationResponse.Settings> settings(Authentication auth, @PathVariable Integer id) {
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(calculations.settings(companies.requireCompanyId(auth.getName()), id));
    }

    @PutMapping
    public GroupEnergyCalculationResponse.Settings save(Authentication auth, @PathVariable Integer id,
                                                        @Valid @RequestBody GroupEnergyCalculationConfig body) {
        return calculations.save(companies.requireCompanyId(auth.getName()), id, body);
    }

    @GetMapping("/usage")
    public ResponseEntity<GroupEnergyCalculationResponse> usage(Authentication auth, @PathVariable Integer id,
            @RequestParam LocalDate from, @RequestParam LocalDate to,
            @RequestParam(defaultValue = "Europe/Sofia") String zone) {
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(calculations.calculate(companies.requireCompanyId(auth.getName()), id, from, to, zone));
    }
}
