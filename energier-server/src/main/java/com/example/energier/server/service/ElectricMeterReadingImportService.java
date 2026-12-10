package com.example.energier.server.service;

import com.example.energier.server.model.request.ImportElectricMeterReadingsRequest;
import com.example.energier.server.model.responce.ImportElectricMeterReadingsResponse;
import com.example.energier.server.model.responce.ResolvedImportMeter;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Imports absolute cumulative counter snapshots from the partner's Markeli
 * XLSX export. Existing timestamps are never updated: identical rows are
 * skipped, conflicting rows reject the whole report.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class ElectricMeterReadingImportService {

    private static final ZoneId PARTNER_ZONE = ZoneId.of("Europe/Sofia");
    private static final int MAX_ROWS = 8000;

    private final ElectricMeterRepository meters;
    private final ElectricMeterEnergyReadingRepository readings;
    private final ElectricMeterEnergyUsageService usage;

    /** Matches the UI: NFKC, collapsed whitespace, case-insensitive; never fuzzy. */
    public static String normalizeMeterName(String name) {
        return Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFKC)
                .replaceAll("(?U)\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    public ImportElectricMeterReadingsResponse importReadings(
            Integer companyId,
            ImportElectricMeterReadingsRequest request
    ) {
        validateRequest(request);

        // A company-scoped lock prevents two imports from both deciding a
        // timestamp is new and racing into the unique constraint.
        List<ElectricMeter> companyMeters = meters.findAllByCompany_IdOrderByIdAscForUpdate(companyId);
        Map<String, List<ElectricMeter>> byName = companyMeters.stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .collect(Collectors.groupingBy(meter -> normalizeMeterName(meter.getName())));
        Map<Integer, ElectricMeter> meterById = companyMeters.stream()
                .collect(Collectors.toMap(ElectricMeter::getId, meter -> meter));

        Map<Integer, Map<Instant, ImportElectricMeterReadingsRequest.Row>> candidates = new LinkedHashMap<>();
        Map<String, Integer> unmatched = new LinkedHashMap<>();
        Set<String> seenKeys = new HashSet<>();

        for (ImportElectricMeterReadingsRequest.Row row : request.getReadings()) {
            validateRow(row);
            List<ElectricMeter> matches = byName.getOrDefault(normalizeMeterName(row.getMeterName()), List.of());
            if (matches.size() != 1) {
                // Unknown and ambiguous names are reported and skipped; they
                // never stop the correctly matched part of a whole-plant export.
                String label = row.getMeterName() == null ? "" : row.getMeterName().trim();
                unmatched.merge(label, 1, Integer::sum);
                continue;
            }
            ElectricMeter meter = matches.get(0);
            Instant instant = parsePartnerTimestamp(row.getTimestamp(), row.getSourceRow());
            String key = meter.getId() + ":" + instant;
            if (!seenKeys.add(key)) {
                throw bad("Duplicate meter/time in the selected files at report row " + row.getSourceRow());
            }
            candidates.computeIfAbsent(meter.getId(), ignored -> new LinkedHashMap<>()).put(instant, row);
        }

        // Validate every row and every existing counter before writing anything.
        Map<Integer, Set<Instant>> existingTimes = new HashMap<>();
        for (var entry : candidates.entrySet()) {
            List<ElectricMeterEnergyReading> existing = readings.findForImport(entry.getKey(), entry.getValue().keySet());
            Set<Instant> found = new HashSet<>();
            for (ElectricMeterEnergyReading current : existing) {
                ImportElectricMeterReadingsRequest.Row row = entry.getValue().get(current.getCreatedOn());
                if (!sameCounters(current, row)) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "A different value already exists for " + meterById.get(entry.getKey()).getName()
                                    + " at " + row.getTimestamp());
                }
                found.add(current.getCreatedOn());
            }
            existingTimes.put(entry.getKey(), found);
        }

        List<ElectricMeterEnergyReading> toSave = new ArrayList<>();
        Map<Integer, int[]> counts = new LinkedHashMap<>();
        for (var entry : candidates.entrySet()) {
            int[] meterCounts = counts.computeIfAbsent(entry.getKey(), ignored -> new int[2]);
            for (var rowEntry : entry.getValue().entrySet()) {
                if (existingTimes.get(entry.getKey()).contains(rowEntry.getKey())) {
                    meterCounts[1]++;
                    continue;
                }
                ImportElectricMeterReadingsRequest.Row row = rowEntry.getValue();
                toSave.add(ElectricMeterEnergyReading.builder()
                        .meter(meterById.get(entry.getKey()))
                        .totalActiveEnergyImportTariff1(row.getActiveImport())
                        .totalActiveEnergyImportTariff2(0)
                        .totalActiveEnergyExportTariff1(row.getActiveExport())
                        .totalActiveEnergyExportTariff2(0)
                        .totalReactiveEnergyImportTariff1(row.getReactiveImport())
                        .totalReactiveEnergyImportTariff2(0)
                        .totalReactiveEnergyExportTariff1(row.getReactiveExport())
                        .totalReactiveEnergyExportTariff2(0)
                        .totalApparentEnergyTariff1(row.getApparent())
                        .totalApparentEnergyTariff2(0)
                        .createdOn(rowEntry.getKey())
                        .build());
                meterCounts[0]++;
            }
        }

        readings.saveAll(toSave);
        readings.flush();
        // Recompute usage intervals only for meters that received new snapshots.
        for (Integer meterId : candidates.keySet()) {
            if (counts.get(meterId)[0] > 0) usage.refreshAll(meterId);
        }

        List<ResolvedImportMeter> matched = counts.entrySet().stream()
                .map(entry -> new ResolvedImportMeter(
                        entry.getKey(),
                        meterById.get(entry.getKey()).getName(),
                        entry.getValue()[0],
                        entry.getValue()[1]))
                .toList();
        int imported = counts.values().stream().mapToInt(value -> value[0]).sum();
        int skipped = counts.values().stream().mapToInt(value -> value[1]).sum();
        return new ImportElectricMeterReadingsResponse(imported, skipped, unmatched, matched);
    }

    private void validateRequest(ImportElectricMeterReadingsRequest request) {
        if (request == null
                || request.getFileName() == null
                || request.getFileName().length() > 255
                || !request.getFileName().toLowerCase(Locale.ROOT).endsWith(".xlsx")
                || request.getReadings() == null
                || request.getReadings().isEmpty()
                || request.getReadings().size() > MAX_ROWS) {
            throw bad("Only non-empty .xlsx reports with at most " + MAX_ROWS + " rows are supported");
        }
    }

    private void validateRow(ImportElectricMeterReadingsRequest.Row row) {
        if (row == null) throw bad("Empty report row");
        String name = normalizeMeterName(row.getMeterName());
        if (name.isEmpty() || name.length() > 255
                || !valid(row.getActiveImport()) || !valid(row.getActiveExport())
                || !valid(row.getReactiveImport()) || !valid(row.getReactiveExport())
                || !valid(row.getApparent())) {
            throw bad("Invalid meter name or counter value at report row " + row.getSourceRow());
        }
    }

    /**
     * The partner report has no offset. Resolve it explicitly as Europe/Sofia.
     * For the repeated 03:xx hour on the October DST change, Java chooses the
     * earlier (+03:00) occurrence, which is deterministic and matches the
     * supplied export (one row per meter in that hour).
     */
    private Instant parsePartnerTimestamp(String text, Integer row) {
        if (text == null || text.isBlank()) throw bad("Missing reading timestamp at report row " + row);
        try {
            return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    .atZone(PARTNER_ZONE)
                    .toInstant();
        } catch (DateTimeParseException e) {
            throw bad("Invalid reading date/time at report row " + row);
        }
    }

    private boolean sameCounters(ElectricMeterEnergyReading reading, ImportElectricMeterReadingsRequest.Row row) {
        return Double.compare(reading.getTotalActiveEnergyImportTariff1(), row.getActiveImport()) == 0
                && Double.compare(reading.getTotalActiveEnergyExportTariff1(), row.getActiveExport()) == 0
                && Double.compare(reading.getTotalReactiveEnergyImportTariff1(), row.getReactiveImport()) == 0
                && Double.compare(reading.getTotalReactiveEnergyExportTariff1(), row.getReactiveExport()) == 0
                && Double.compare(reading.getTotalApparentEnergyTariff1(), row.getApparent()) == 0
                // The partner export has no tariff 2; an existing manual tariff-2
                // value is a real difference and must block, never be skipped.
                && Double.compare(reading.getTotalActiveEnergyImportTariff2(), 0) == 0
                && Double.compare(reading.getTotalActiveEnergyExportTariff2(), 0) == 0
                && Double.compare(reading.getTotalReactiveEnergyImportTariff2(), 0) == 0
                && Double.compare(reading.getTotalReactiveEnergyExportTariff2(), 0) == 0
                && Double.compare(reading.getTotalApparentEnergyTariff2(), 0) == 0;
    }

    private boolean valid(Double value) {
        return value != null && Double.isFinite(value) && value >= 0;
    }

    private ResponseStatusException bad(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
