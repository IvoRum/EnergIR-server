package com.example.energier.server.service;

import com.example.energier.server.model.request.SolarYieldImportRequest;
import com.example.energier.server.model.responce.SolarYieldImportResponse;
import com.example.energier.server.persistence.SolarPanel;
import com.example.energier.server.persistence.SolarReading;
import com.example.energier.server.repository.SolarPanelRepository;
import com.example.energier.server.repository.SolarReadingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class SolarYieldImportService {
    private final SolarPanelRepository panels;
    private final SolarReadingRepository readings;
    private final SolarService solarService;

    public static String normalizedName(String name) {
        return Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFKC)
                .replaceAll("(?U)\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    /** All-or-nothing, tenant-scoped and safe to submit again after a lost response. */
    public SolarYieldImportResponse importYield(Integer companyId, SolarYieldImportRequest request) {
        if (request == null || request.getRows() == null || request.getRows().isEmpty() || request.getRows().size() > 2000) {
            throw bad("Import must contain between 1 and 2000 inverter rows");
        }
        if (request.getFileName() == null || request.getFileName().length() > 255 ||
                !request.getFileName().toLowerCase(Locale.ROOT).endsWith(".xlsx")) throw bad("Only .xlsx inverter reports are supported");
        LocalDate date;
        try { date = LocalDate.parse(request.getDate()); }
        catch (Exception e) { throw bad("A valid report date is required"); }
        if (date.isAfter(LocalDate.now())) throw bad("The report date cannot be in the future");

        // A locked, ordered company list prevents simultaneous imports from racing.
        // Include legacy rows where archived=null (equivalent to active).
        List<SolarPanel> companyPanels = panels.findAllForYieldImport(companyId);
        Map<String, List<SolarPanel>> byName = companyPanels.stream()
                .filter(p -> !Boolean.TRUE.equals(p.getArchived()))
                .collect(Collectors.groupingBy(p -> normalizedName(p.getName())));
        Set<String> names = new HashSet<>();
        List<SolarReading> pending = new ArrayList<>();
        Map<Integer, SolarPanel> touched = new LinkedHashMap<>();
        int skipped = 0;
        Instant recordedOn = date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant();

        for (SolarYieldImportRequest.Row row : request.getRows()) {
            if (row == null) throw bad("Empty inverter row");
            String name = normalizedName(row.getDeviceName());
            if (name.isEmpty() || name.length() > 255 || row.getYieldKwh() == null ||
                    !Double.isFinite(row.getYieldKwh()) || row.getYieldKwh() < 0) throw bad("Invalid device name or yield at row " + row.getSourceRow());
            if (!names.add(name)) throw bad("Duplicate device in report: " + row.getDeviceName());
            List<SolarPanel> matches = byName.getOrDefault(name, List.of());
            if (matches.size() != 1) throw bad("Device must match exactly one active solar panel in this factory: " + row.getDeviceName());
            SolarPanel panel = matches.get(0);
            String key = panel.getId() + ":" + date;
            SolarReading existing = readings.findByImportKey(key).orElse(null);
            touched.put(panel.getId(), panel);
            if (existing != null) {
                if (!"kWh".equals(existing.getUnit()) || Double.compare(existing.getPowerOutput(), row.getYieldKwh()) != 0) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "A different yield is already recorded for " + panel.getName() + " on " + date);
                }
                skipped++;
                continue;
            }
            pending.add(SolarReading.builder().panel(panel).powerOutput(row.getYieldKwh()).unit("kWh")
                    .recordedOn(recordedOn).createdOn(Instant.now()).importKey(key).importSource(request.getFileName()).build());
        }

        // No writes occur until every row has been validated.
        readings.saveAllAndFlush(pending);
        for (SolarPanel panel : touched.values()) {
            if (panel.getLastUpdated() == null || panel.getLastUpdated().isBefore(recordedOn)) panel.setLastUpdated(recordedOn);
            // Daily kWh must never replace instantaneous kW, status or efficiency.
        }
        panels.saveAll(touched.values());
        return new SolarYieldImportResponse(pending.size(), skipped,
                touched.keySet().stream().map(id -> solarService.getById(companyId, id)).toList());
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
