package com.example.energier.server.controller;

import com.example.energier.server.model.request.CreateElectricMeterAmperageReadingRequest;
import com.example.energier.server.model.responce.ElectricMeterAmperageReadingResponse;
import com.example.energier.server.model.responce.PagedResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.ElectricMeterAmperageReadingService;
import com.example.energier.server.service.ElectricMeterService;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

/**
 * Phase amperage samples for electric meters.
 *
 * <p>The edge device posts raw phase currents to
 * {@code POST /api/v1/readings/amperage}. The query endpoints return the same
 * values unchanged.</p>
 */
@RestController
@RequiredArgsConstructor
public class ElectricMeterAmperageReadingController {

    private static final int DEFAULT_LIMIT = 100;
    private static final int MAX_LIMIT = 1000;
    private static final int DEFAULT_PAGE_SIZE = 100;

    private final ElectricMeterAmperageReadingService amperageService;
    private final ElectricMeterService electricMeterService;
    private final CompanyService companyService;

    /** Edge device ingestion. Values are stored exactly as received. */
    @PostMapping("/api/v1/readings/amperage")
    public ResponseEntity<ElectricMeterAmperageReadingResponse> create(
            Authentication authentication,
            @Valid @RequestBody CreateElectricMeterAmperageReadingRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(amperageService.create(companyId, request));
    }

    /** List form, e.g. for a chart or the latest amperage samples. */
    @GetMapping("/api/v1/meters/{meterId}/amperage-readings")
    public ResponseEntity<List<ElectricMeterAmperageReadingResponse>> getHistory(
            Authentication authentication,
            @PathVariable Integer meterId,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) Integer limit,
            @RequestParam(defaultValue = "desc") String order
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        electricMeterService.getById(companyId, meterId);

        int effectiveLimit = limit == null
                ? DEFAULT_LIMIT
                : Math.min(Math.max(1, limit), MAX_LIMIT);
        return ResponseEntity.ok(amperageService.getHistory(
                meterId, from, to, effectiveLimit, order));
    }

    /** Page form for reports and statistics. */
    @GetMapping("/api/v1/meters/{meterId}/amperage-readings/page")
    public ResponseEntity<PagedResponse<ElectricMeterAmperageReadingResponse>> getPage(
            Authentication authentication,
            @PathVariable Integer meterId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(defaultValue = "desc") String order,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        electricMeterService.getById(companyId, meterId);

        int effectivePage = Math.max(0, page);
        int effectiveSize = size <= 0
                ? DEFAULT_PAGE_SIZE
                : Math.min(size, MAX_LIMIT);
        return ResponseEntity.ok(amperageService.getPage(
                meterId, from, to, effectivePage, effectiveSize, order));
    }
}
