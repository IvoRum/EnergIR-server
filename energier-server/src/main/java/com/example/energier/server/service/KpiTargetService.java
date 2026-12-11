package com.example.energier.server.service;

import com.example.energier.server.model.KpiCode;
import com.example.energier.server.model.request.KpiTargetRequest;
import com.example.energier.server.model.responce.KpiTargetHistoryResponse;
import com.example.energier.server.model.responce.KpiTargetResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.KpiTarget;
import com.example.energier.server.persistence.KpiTargetHistory;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.KpiTargetHistoryRepository;
import com.example.energier.server.repository.KpiTargetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * KPI targets are stored per company, code, year and month. If no row exists
 * the code's default is used; compressed air has no default and starts as "no target".
 *
 * <p>Every real change is also written to {@code kpi_target_history}. History
 * is append-only: rows are never updated or deleted.</p>
 */
@Service
@Transactional
@RequiredArgsConstructor
public class KpiTargetService {

    private final KpiTargetRepository targetRepository;
    private final KpiTargetHistoryRepository historyRepository;
    private final CompanyRepository companyRepository;

    @Transactional(readOnly = true)
    public Map<KpiCode, Map<Integer, Double>> effectiveTargets(Integer companyId, int year) {
        Map<String, KpiTarget> saved = new HashMap<>();
        for (KpiTarget row : targetRepository.findAllByCompany_IdAndYear(companyId, year)) {
            saved.put(key(row.getCode(), row.getMonth()), row);
        }

        Map<KpiCode, Map<Integer, Double>> result = new EnumMap<>(KpiCode.class);
        for (KpiCode code : KpiCode.values()) {
            Map<Integer, Double> months = new HashMap<>();
            for (int month = 1; month <= 12; month++) {
                KpiTarget row = saved.get(key(code.name(), month));
                double value = row != null ? row.getTargetValue() : code.getDefaultTarget();
                // Legacy air-volume targets cannot be compared to kWh/m3.
                // Keep the stored row/history until the user sets a new target.
                if (code == KpiCode.COMPRESSED_AIR && row != null &&
                        (row.getUnit() == null ||
                        !code.getUnit().equalsIgnoreCase(row.getUnit().replace("³", "3").trim()))) {
                    value = 0;
                }
                months.put(month, value > 0 ? value : null);
            }
            result.put(code, months);
        }
        return result;
    }

    /**
     * Effective unit for each month of one fixed KPI. A missing row uses the
     * code's current unit; a stored row keeps the unit it was saved with so
     * callers can convert legacy targets (for example old m3/kg gas targets).
     */
    @Transactional(readOnly = true)
    public Map<Integer, String> effectiveUnits(Integer companyId, int year, KpiCode code) {
        Map<Integer, KpiTarget> saved = new HashMap<>();
        for (KpiTarget row : targetRepository.findAllByCompany_IdAndYear(companyId, year)) {
            if (code.name().equals(row.getCode())) {
                saved.put(row.getMonth(), row);
            }
        }
        Map<Integer, String> result = new HashMap<>();
        for (int month = 1; month <= 12; month++) {
            KpiTarget row = saved.get(month);
            // Null on a stored row means its unit predates the unit field, so
            // leave it null and let the caller treat it as legacy.
            result.put(month, row == null ? code.getUnit() : row.getUnit());
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<KpiTargetResponse> getTargets(Integer companyId, int year) {
        int effectiveYear = requireYear(year);
        Map<String, KpiTarget> saved = new HashMap<>();
        for (KpiTarget row : targetRepository.findAllByCompany_IdAndYear(companyId, effectiveYear)) {
            saved.put(key(row.getCode(), row.getMonth()), row);
        }

        List<KpiTargetHistory> history = historyRepository
                .findAllByCompany_IdAndYearOrderByChangedAtDescIdDesc(companyId, effectiveYear);
        Map<String, HistorySummary> historyByCell = summarise(history);

        List<KpiTargetResponse> result = new ArrayList<>();
        for (KpiCode code : KpiCode.values()) {
            for (int month = 1; month <= 12; month++) {
                KpiTarget row = saved.get(key(code.name(), month));
                result.add(toResponse(
                        row,
                        code,
                        effectiveYear,
                        month,
                        row == null,
                        historyByCell.get(key(code.name(), month))));
            }
        }
        result.sort(Comparator.comparing(KpiTargetResponse::getCode)
                .thenComparingInt(KpiTargetResponse::getMonth));
        return result;
    }

    @Transactional(readOnly = true)
    public List<KpiTargetHistoryResponse> getHistory(
            Integer companyId, Integer year, Integer month, String codeValue) {
        if (year != null) {
            requireYear(year);
        }
        if (month != null) {
            requireMonth(month);
        }
        KpiCode code = null;
        if (codeValue != null && !codeValue.isBlank()) {
            code = parseCode(codeValue);
        }
        return historyRepository.findHistory(companyId, year, month, code == null ? null : code.name()).stream()
                .map(this::toHistoryResponse)
                .toList();
    }

    public List<KpiTargetResponse> upsertAll(
            Integer companyId, List<KpiTargetRequest> requests, String changedBy) {
        if (requests == null || requests.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one target is required");
        }
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));

        List<KpiTargetResponse> result = new ArrayList<>(requests.size());
        for (KpiTargetRequest request : requests) {
            result.add(upsert(company, request, changedBy));
        }
        return result;
    }

    /** Creates explicit rows for every category and month using the defaults. */
    public List<KpiTargetResponse> seedDefaults(Integer companyId, int year) {
        int effectiveYear = requireYear(year);
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));

        Map<String, KpiTarget> existing = new HashMap<>();
        for (KpiTarget row : targetRepository.findAllByCompany_IdAndYear(companyId, effectiveYear)) {
            existing.put(key(row.getCode(), row.getMonth()), row);
        }

        List<KpiTarget> toCreate = new ArrayList<>();
        List<KpiTargetHistory> history = new ArrayList<>();
        Instant now = Instant.now();
        for (KpiCode code : KpiCode.values()) {
            for (int month = 1; month <= 12; month++) {
                if (!existing.containsKey(key(code.name(), month))) {
                    KpiTarget row = KpiTarget.builder()
                            .company(company)
                            .code(code.name())
                            .year(effectiveYear)
                            .month(month)
                            .targetValue(code.getDefaultTarget())
                            .unit(code.getUnit())
                            .createdOn(now)
                            .updatedOn(now)
                            .updatedBy("system")
                            .build();
                    toCreate.add(row);
                    history.add(KpiTargetHistory.builder()
                            .company(company)
                            .code(code.name())
                            .year(effectiveYear)
                            .month(month)
                            .oldValue(null)
                            .newValue(code.getDefaultTarget() > 0 ? code.getDefaultTarget() : null)
                            .oldUnit(null)
                            .newUnit(code.getUnit())
                            .changeType("SEED")
                            .changedBy("system")
                            .changedAt(now)
                            .reason("ISO 50001 default target")
                            .build());
                }
            }
        }
        if (!toCreate.isEmpty()) {
            targetRepository.saveAll(toCreate);
            historyRepository.saveAll(history);
        }
        return getTargets(companyId, effectiveYear);
    }

    private KpiTargetResponse upsert(Company company, KpiTargetRequest request, String changedBy) {
        KpiCode code = parseCode(request.getCode());
        int year = requireYear(request.getYear());
        int month = requireMonth(request.getMonth());
        double target = requireTarget(request.getTarget());
        String unit = request.getUnit() == null || request.getUnit().isBlank()
                ? code.getUnit()
                : request.getUnit().trim();

        KpiTarget row = targetRepository
                .findByCompany_IdAndCodeAndYearAndMonth(company.getId(), code.name(), year, month)
                .orElse(null);
        boolean exists = row != null;
        Double oldValue = exists ? row.getTargetValue() : null;
        String oldUnit = exists ? row.getUnit() : null;
        boolean unitChanged = !Objects.equals(oldUnit, unit);
        boolean valueChanged = !exists || Double.compare(oldValue == null ? 0 : oldValue, target) != 0;

        if (exists && !valueChanged && !unitChanged) {
            // No-op: keep the existing row and do not touch history.
            return toResponse(row, code, year, month, false, null);
        }

        String changeType;
        if (target <= 0) {
            changeType = "CLEAR";
        } else if (!exists) {
            changeType = "CREATE";
        } else {
            changeType = "UPDATE";
        }

        Instant now = Instant.now();
        if (!exists) {
            row = KpiTarget.builder()
                    .company(company)
                    .code(code.name())
                    .year(year)
                    .month(month)
                    .createdOn(now)
                    .build();
        }
        row.setTargetValue(target);
        row.setUnit(unit);
        row.setUpdatedOn(now);
        row.setUpdatedBy(changedBy);
        KpiTarget saved = targetRepository.save(row);

        historyRepository.save(KpiTargetHistory.builder()
                .company(company)
                .code(code.name())
                .year(year)
                .month(month)
                .oldValue(oldValue)
                .newValue(target > 0 ? target : null)
                .oldUnit(oldUnit)
                .newUnit(unit)
                .changeType(changeType)
                .changedBy(changedBy)
                .changedAt(now)
                .reason(request.getReason())
                .build());

        return toResponse(saved, code, year, month, false, new HistorySummary(1, now, changedBy));
    }

    private KpiTargetResponse toResponse(
            KpiTarget row,
            KpiCode code,
            int year,
            int month,
            boolean fallback,
            HistorySummary history) {
        KpiTargetResponse.KpiTargetResponseBuilder builder = KpiTargetResponse.builder()
                .id(row == null ? null : row.getId())
                .code(code.name())
                .name(code.getDisplayName())
                .year(year)
                .month(month)
                .target(row == null ? code.getDefaultTarget() : row.getTargetValue())
                .unit(row == null ? code.getUnit() : row.getUnit())
                .explicit(!fallback)
                .updatedBy(row == null ? null : row.getUpdatedBy())
                .updatedAt(row == null ? null : row.getUpdatedOn());
        if (history != null) {
            builder.lastChangedAt(history.lastChangedAt)
                    .lastChangedBy(history.lastChangedBy)
                    .changeCount(history.changeCount);
        } else if (row != null) {
            builder.lastChangedAt(row.getUpdatedOn())
                    .lastChangedBy(row.getUpdatedBy())
                    .changeCount(0);
        }
        return builder.build();
    }

    private KpiTargetHistoryResponse toHistoryResponse(KpiTargetHistory row) {
        return KpiTargetHistoryResponse.builder()
                .id(row.getId())
                .code(row.getCode())
                .name(displayName(row.getCode()))
                .year(row.getYear())
                .month(row.getMonth())
                .oldValue(row.getOldValue())
                .newValue(row.getNewValue())
                .oldUnit(row.getOldUnit())
                .newUnit(row.getNewUnit())
                .changeType(row.getChangeType())
                .changedBy(row.getChangedBy())
                .changedAt(row.getChangedAt())
                .reason(row.getReason())
                .build();
    }

    /** Newest-first list → per-cell latest change + count. */
    private Map<String, HistorySummary> summarise(List<KpiTargetHistory> history) {
        Map<String, HistorySummary> result = new HashMap<>();
        Map<String, Long> counts = new HashMap<>();
        for (KpiTargetHistory row : history) {
            String key = key(row.getCode(), row.getMonth());
            counts.merge(key, 1L, Long::sum);
            result.putIfAbsent(key, new HistorySummary(
                    counts.get(key),
                    row.getChangedAt(),
                    row.getChangedBy()));
        }
        // count is final: recompute with the full count
        for (Map.Entry<String, HistorySummary> entry : result.entrySet()) {
            HistorySummary summary = entry.getValue();
            summary.changeCount = counts.getOrDefault(entry.getKey(), summary.changeCount);
        }
        return result;
    }

    private String key(String code, int month) {
        return code + ":" + month;
    }

    private String displayName(String code) {
        try {
            return KpiCode.from(code).getDisplayName();
        } catch (RuntimeException e) {
            return code;
        }
    }

    private KpiCode parseCode(String value) {
        try {
            KpiCode code = KpiCode.from(value);
            if (code == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "KPI code is required");
            }
            return code;
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    private int requireYear(Integer year) {
        if (year == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Year is required");
        }
        if (year < 2000 || year > 2100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Year must be between 2000 and 2100");
        }
        return year;
    }

    private int requireMonth(Integer month) {
        if (month == null || month < 1 || month > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Month must be between 1 and 12");
        }
        return month;
    }

    private double requireTarget(Double target) {
        if (target == null || !Double.isFinite(target) || target < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Target must be a finite number greater than or equal to zero");
        }
        return target;
    }

    private static final class HistorySummary {
        private long changeCount;
        private final Instant lastChangedAt;
        private final String lastChangedBy;

        private HistorySummary(long changeCount, Instant lastChangedAt, String lastChangedBy) {
            this.changeCount = changeCount;
            this.lastChangedAt = lastChangedAt;
            this.lastChangedBy = lastChangedBy;
        }
    }
}
