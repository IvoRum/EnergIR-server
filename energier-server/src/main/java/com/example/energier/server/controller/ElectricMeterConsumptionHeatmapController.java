package com.example.energier.server.controller;

import com.example.energier.server.model.responce.ElectricMeterConsumptionHeatmapResponse;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.ElectricMeterConsumptionHeatmapService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequiredArgsConstructor
public class ElectricMeterConsumptionHeatmapController {
    private final CompanyService companyService;
    private final ElectricMeterConsumptionHeatmapService heatmapService;

    @GetMapping("/api/v1/meters/{meterId}/consumption-heatmap")
    public ElectricMeterConsumptionHeatmapResponse getHeatmap(
            Authentication authentication,
            @PathVariable Integer meterId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @RequestParam(defaultValue = "Europe/Sofia") String timeZone) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return heatmapService.getHeatmap(companyId, meterId, weekStart, timeZone);
    }
}
