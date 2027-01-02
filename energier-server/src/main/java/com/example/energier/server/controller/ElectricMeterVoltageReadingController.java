package com.example.energier.server.controller;

import com.example.energier.server.model.request.CreateElectricMeterVoltageReadingRequest;
import com.example.energier.server.model.responce.ElectricMeterVoltageReadingResponse;
import com.example.energier.server.model.responce.PagedResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.ElectricMeterService;
import com.example.energier.server.service.ElectricMeterVoltageReadingService;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

/**
 * Voltage samples for electric meters.
 *
 * <p>The edge device posts raw phase voltages to
 * {@code POST /api/v1/readings/voltage}. The query endpoints return the same
 * values unchanged.</p>
 */
@RestController
@RequiredArgsConstructor
public class ElectricMeterVoltageReadingController {

    private static final int DEFAULT_LIMIT = 100;
    private static final int MAX_LIMIT = 1000;
    private static final int DEFAULT_PAGE_SIZE = 100;

    private final ElectricMeterVoltageReadingService voltageService;
    private final ElectricMeterService electricMeterService;
    private final CompanyService companyService;

    /** Edge device ingestion. Values are stored exactly as received. */
    @PostMapping("/api/v1/readings/voltage")
    public ResponseEntity<ElectricMeterVoltageReadingResponse> create(
            Authentication authentication,
            @Valid @RequestBody CreateElectricMeterVoltageReadingRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(voltageService.create(companyId, request));
    }

    /** List form, e.g. for a chart or the latest voltage samples. */
    @GetMapping("/api/v1/meters/{meterId}/voltage-readings")
    public ResponseEntity<List<ElectricMeterVoltageReadingResponse>> getHistory(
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
        return ResponseEntity.ok(voltageService.getHistory(
                meterId, from, to, effectiveLimit, order));
    }

    /** Page form for reports and statistics. */
    @GetMapping("/api/v1/meters/{meterId}/voltage-readings/page")
    public ResponseEntity<PagedResponse<ElectricMeterVoltageReadingResponse>> getPage(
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
        return ResponseEntity.ok(voltageService.getPage(
                meterId, from, to, effectivePage, effectiveSize, order));
    }
}
