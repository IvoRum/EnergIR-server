package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.CompleteLiveMeasurementRequest;
import com.example.energier.server.model.responce.LiveMeasurementResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.LiveMeasurementService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LiveMeasurementController {
    private final CompanyService companies;
    private final LiveMeasurementService measurements;

    @PostMapping("/meters/{meterId}/live-measurements")
    public ResponseEntity<LiveMeasurementResponse> request(Authentication auth, @PathVariable Integer meterId) {
        return ResponseEntity.accepted().header("Cache-Control", "no-store")
                .body(measurements.request(companies.requireCompanyId(auth.getName()), meterId));
    }

    @GetMapping("/meters/{meterId}/live-measurements/{id}")
    public ResponseEntity<LiveMeasurementResponse> get(Authentication auth, @PathVariable Integer meterId, @PathVariable String id) {
        return ResponseEntity.ok().header("Cache-Control", "no-store")
                .body(measurements.get(companies.requireCompanyId(auth.getName()), meterId, id));
    }

    @PostMapping("/live-measurements/edge/{edgeId}/claim")
    public ResponseEntity<LiveMeasurementResponse> claim(Authentication auth, @PathVariable String edgeId) {
        var command = measurements.claim(companies.requireCompanyId(auth.getName()), edgeId);
        return command == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(command);
    }

    @PutMapping("/live-measurements/edge/{edgeId}/{id}")
    public ResponseEntity<LiveMeasurementResponse> complete(Authentication auth, @PathVariable String edgeId,
            @PathVariable String id, @Valid @RequestBody CompleteLiveMeasurementRequest body) {
        return ResponseEntity.ok(measurements.complete(companies.requireCompanyId(auth.getName()), edgeId, id, body));
    }
}
