package com.example.energier.server.controller;

import com.example.energier.server.model.request.CreateElectricMeterEnergyReadingRequest;
import com.example.energier.server.model.request.CreateMeterReadingRequest;
import com.example.energier.server.model.request.ImportElectricMeterReadingsRequest;
import com.example.energier.server.model.request.UpdateElectricMeterEnergyReadingRequest;
import com.example.energier.server.model.responce.ElectricMeterEnergyReadingResponse;
import com.example.energier.server.model.responce.ImportElectricMeterReadingsResponse;
import com.example.energier.server.model.responce.PagedResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.ElectricMeterEnergyReadingService;
import com.example.energier.server.service.ElectricMeterReadingImportService;
import com.example.energier.server.service.ElectricMeterService;
import lombok.RequiredArgsConstructor;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class ElectricMeterEnergyReadingController {

    private static final int DEFAULT_LIMIT = 100;
    private static final int MAX_LIMIT = 1000;

    private final ElectricMeterEnergyReadingService readingService;
    private final ElectricMeterService electricMeterService;
    private final CompanyService companyService;
    private final ElectricMeterReadingImportService readingImportService;

    /**
     * Appends absolute partner counter snapshots by meter name. Never updates an
     * existing timestamp: identical rows are skipped, conflicting rows 409.
     */
    @PostMapping("/api/v1/meters/import-readings")
    public ResponseEntity<ImportElectricMeterReadingsResponse> importReadings(
            Authentication authentication,
            @Valid @RequestBody ImportElectricMeterReadingsRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(readingImportService.importReadings(companyId, request));
    }

    @PostMapping("/api/v1/readings")
    public ResponseEntity<ElectricMeterEnergyReadingResponse> create(
            Authentication authentication,
            @Valid @RequestBody CreateElectricMeterEnergyReadingRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED).body(readingService.create(companyId, request));
    }

    @PostMapping("/api/v1/meters/{meterId}/readings")
    public ResponseEntity<ElectricMeterEnergyReadingResponse> createForMeter(
            Authentication authentication,
            @PathVariable Integer meterId,
            @Valid @RequestBody CreateMeterReadingRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(readingService.createForMeter(companyId, meterId, request));
    }

    @GetMapping("/api/v1/meters/{meterId}/readings")
    public ResponseEntity<List<ElectricMeterEnergyReadingResponse>> getHistory(
            Authentication authentication,
            @PathVariable Integer meterId,
            @RequestParam(required = false) Instant since,
            @RequestParam(required = false) Integer limit
    ) {
        // Ensure the meter belongs to the caller's company (404 otherwise).
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        electricMeterService.getById(companyId, meterId);

        int effectiveLimit = limit == null ? DEFAULT_LIMIT : Math.min(Math.max(1, limit), MAX_LIMIT);
        return ResponseEntity.ok(readingService.getHistory(meterId, since, effectiveLimit));
    }

    /** Corrects one stored reading (cumulative counters and/or timestamp). */
    /** Paginated history. Newest first by default; `from`/`to` are ISO instants. */
    @GetMapping("/api/v1/meters/{meterId}/readings/page")
    public ResponseEntity<PagedResponse<ElectricMeterEnergyReadingResponse>> getHistoryPage(
            Authentication authentication,
            @PathVariable Integer meterId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "desc") String order,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        electricMeterService.getById(companyId, meterId);

        int effectivePage = Math.max(0, page);
        int effectiveSize = Math.min(Math.max(1, size), 200);
        return ResponseEntity.ok(
                readingService.getHistoryPage(meterId, from, to, effectivePage, effectiveSize, order));
    }

    @PutMapping("/api/v1/meters/{meterId}/readings/{readingId}")
    public ResponseEntity<ElectricMeterEnergyReadingResponse> updateReading(
            Authentication authentication,
            @PathVariable Integer meterId,
            @PathVariable Long readingId,
            @Valid @RequestBody UpdateElectricMeterEnergyReadingRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(readingService.updateReading(companyId, meterId, readingId, request));
    }

    @DeleteMapping("/api/v1/meters/{meterId}/readings/{readingId}")
    public ResponseEntity<Void> deleteReading(
            Authentication authentication,
            @PathVariable Integer meterId,
            @PathVariable Long readingId
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        readingService.deleteReading(companyId, meterId, readingId);
        return ResponseEntity.noContent().build();
    }
}
