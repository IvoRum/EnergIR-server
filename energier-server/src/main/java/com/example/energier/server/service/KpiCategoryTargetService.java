package com.example.energier.server.service;

import com.example.energier.server.model.KpiCode;
import com.example.energier.server.model.request.KpiCategoryTargetRequest;
import com.example.energier.server.model.responce.KpiCategoryTargetHistoryResponse;
import com.example.energier.server.model.responce.KpiCategoryTargetResponse;
import com.example.energier.server.persistence.KpiCategory;
import com.example.energier.server.persistence.KpiCategoryTarget;
import com.example.energier.server.persistence.KpiCategoryTargetHistory;
import com.example.energier.server.repository.KpiCategoryRepository;
import com.example.energier.server.repository.KpiCategoryTargetHistoryRepository;
import com.example.energier.server.repository.KpiCategoryTargetRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Targets and append-only change history for client-defined KPI categories. */
@Service
@Transactional
@RequiredArgsConstructor
public class KpiCategoryTargetService {

    private final KpiCategoryRepository categoryRepository;
    private final KpiCategoryTargetRepository targetRepository;
    private final KpiCategoryTargetHistoryRepository historyRepository;

    @Transactional(readOnly = true)
    public Map<Integer, Double> effectiveTargets(Long categoryId, int year) {
        return effectiveTargets(categoryId, year, null);
    }

    /** Optionally require compatible units without relabelling legacy targets. */
    @Transactional(readOnly = true)
    public Map<Integer, Double> effectiveTargets(Long categoryId, int year, String unit) {
        Map<Integer, KpiCategoryTarget> saved = new HashMap<>();
        for (KpiCategoryTarget row : targetRepository.findAllByCategory_IdAndYear(categoryId, year)) {
            saved.put(row.getMonth(), row);
        }
        Map<Integer, Double> result = new HashMap<>();
        for (int month = 1; month <= 12; month++) {
            KpiCategoryTarget row = saved.get(month);
            double value = row == null ? 0.0 : row.getTargetValue();
            if (unit != null && row != null &&
                    (row.getUnit() == null ||
                    !unit.equalsIgnoreCase(row.getUnit().replace("³", "3").trim()))) {
                value = 0;
            }
            result.put(month, value > 0 ? value : null);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public List<KpiCategoryTargetResponse> getTargets(
            Integer companyId, Long categoryId, int year) {
        requireYear(year);
        KpiCategory category = findCategory(companyId, categoryId);
        Map<Integer, KpiCategoryTarget> saved = new HashMap<>();
        for (KpiCategoryTarget row : targetRepository.findAllByCategory_IdAndYear(categoryId, year)) {
            saved.put(row.getMonth(), row);
        }
        Map<Integer, HistorySummary> history = summarise(
                historyRepository.findAllByCategory_IdOrderByChangedAtDescIdDesc(categoryId), year);

        List<KpiCategoryTargetResponse> result = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            KpiCategoryTarget row = saved.get(month);
            result.add(toResponse(category, row, year, month, history.get(month)));
        }
        result.sort(Comparator.comparingInt(KpiCategoryTargetResponse::getMonth));
        return result;
    }

    @Transactional(readOnly = true)
    public List<KpiCategoryTargetHistoryResponse> getHistory(
            Integer companyId, Long categoryId, Integer year, Integer month) {
        KpiCategory category = findCategory(companyId, categoryId);
        if (year != null) requireYear(year);
        if (month != null) requireMonth(month);
        return historyRepository.findHistory(categoryId, year, month).stream()
                .map(row -> toHistoryResponse(category, row))
                .toList();
    }

    public List<KpiCategoryTargetResponse> upsertAll(
            Integer companyId, Long categoryId, List<KpiCategoryTargetRequest> requests,
            String changedBy) {
        if (requests == null || requests.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one target is required");
        }
        KpiCategory category = findCategory(companyId, categoryId);
        List<KpiCategoryTargetResponse> result = new ArrayList<>(requests.size());
        for (KpiCategoryTargetRequest request : requests) {
            result.add(upsert(category, request, changedBy));
        }
        return result;
    }

    private KpiCategoryTargetResponse upsert(
            KpiCategory category, KpiCategoryTargetRequest request, String changedBy) {
        int year = requireYear(request.getYear());
        int month = requireMonth(request.getMonth());
        double target = requireTarget(request.getTarget());
        String unit = request.getUnit() == null || request.getUnit().isBlank()
                ? ("COMPRESSED_AIR".equals(category.getKind())
                    ? KpiCode.COMPRESSED_AIR.getUnit() : category.getUnit())
                : request.getUnit().trim();

        KpiCategoryTarget row = targetRepository
                .findByCategory_IdAndYearAndMonth(category.getId(), year, month)
                .orElse(null);
        boolean exists = row != null;
        Double oldValue = exists ? row.getTargetValue() : null;
        String oldUnit = exists ? row.getUnit() : null;
        boolean unitChanged = !Objects.equals(oldUnit, unit);
        boolean valueChanged = !exists || Double.compare(oldValue == null ? 0 : oldValue, target) != 0;

        if (exists && !valueChanged && !unitChanged) {
            return toResponse(category, row, year, month, null);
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
            row = KpiCategoryTarget.builder()
                    .category(category)
                    .year(year)
                    .month(month)
                    .createdOn(now)
                    .build();
        }
        row.setTargetValue(target);
        row.setUnit(unit);
        row.setUpdatedOn(now);
        row.setUpdatedBy(changedBy);
        KpiCategoryTarget saved = targetRepository.save(row);

        historyRepository.save(KpiCategoryTargetHistory.builder()
                .category(category)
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

        return toResponse(category, saved, year, month,
                new HistorySummary(1, now, changedBy));
    }

    private KpiCategoryTargetResponse toResponse(
            KpiCategory category,
            KpiCategoryTarget row,
            int year,
            int month,
            HistorySummary history) {
        KpiCategoryTargetResponse.KpiCategoryTargetResponseBuilder builder =
                KpiCategoryTargetResponse.builder()
                        .id(row == null ? null : row.getId())
                        .categoryId(category.getId())
                        .categoryCode(category.getCode())
                        .categoryName(category.getName())
                        .year(year)
                        .month(month)
                        .target(row == null ? 0.0 : row.getTargetValue())
                        .unit(row == null ? category.getUnit() : row.getUnit())
                        .explicit(row != null)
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

    private KpiCategoryTargetHistoryResponse toHistoryResponse(
            KpiCategory category, KpiCategoryTargetHistory row) {
        return KpiCategoryTargetHistoryResponse.builder()
                .id(row.getId())
                .categoryId(category.getId())
                .categoryCode(category.getCode())
                .categoryName(category.getName())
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

    private Map<Integer, HistorySummary> summarise(
            List<KpiCategoryTargetHistory> history, int year) {
        Map<Integer, HistorySummary> result = new HashMap<>();
        Map<Integer, Long> counts = new HashMap<>();
        for (KpiCategoryTargetHistory row : history) {
            if (row.getYear() != year) continue;
            int month = row.getMonth();
            counts.merge(month, 1L, Long::sum);
            result.putIfAbsent(month, new HistorySummary(
                    counts.get(month), row.getChangedAt(), row.getChangedBy()));
        }
        for (Map.Entry<Integer, HistorySummary> entry : result.entrySet()) {
            entry.getValue().changeCount = counts.getOrDefault(entry.getKey(), 1L);
        }
        return result;
    }

    private KpiCategory findCategory(Integer companyId, Long categoryId) {
        return categoryRepository.findByIdAndCompany_Id(categoryId, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "KPI category with id " + categoryId + " not found"));
    }

    private int requireYear(Integer year) {
        if (year == null || year < 2000 || year > 2100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Year must be between 2000 and 2100");
        }
        return year;
    }

    private int requireMonth(Integer month) {
        if (month == null || month < 1 || month > 12) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Month must be between 1 and 12");
        }
        return month;
    }

    private double requireTarget(Double target) {
        if (target == null || !Double.isFinite(target) || target < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Target must be a finite number greater than or equal to zero");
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
