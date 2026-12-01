package com.example.energier.server.service;

import com.example.energier.server.model.KpiCode;
import com.example.energier.server.model.request.KpiTargetRequest;
import com.example.energier.server.model.responce.KpiTargetResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.KpiTarget;
import com.example.energier.server.repository.CompanyRepository;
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

/**
 * KPI targets are stored per company, category, year and month. If no row
 * exists the ISO 50001 default for the category is used, so a fresh company
 * still gets meaningful KPI values.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class KpiTargetService {

    private final KpiTargetRepository targetRepository;
    private final CompanyRepository companyRepository;

    /**
     * Effective targets for a year, keyed by code and month. A null value
     * means the category has no target (the workbook uses zero for Priemno and
     * Other).
     */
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
                KpiTarget row = saved.get(key(code, month));
                double value = row != null ? row.getTargetValue() : code.getDefaultTarget();
                months.put(month, value > 0 ? value : null);
            }
            result.put(code, months);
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

        List<KpiTargetResponse> result = new ArrayList<>();
        for (KpiCode code : KpiCode.values()) {
            for (int month = 1; month <= 12; month++) {
                KpiTarget row = saved.get(key(code, month));
                result.add(KpiTargetResponse.builder()
                        .id(row == null ? null : row.getId())
                        .code(code.name())
                        .name(code.getDisplayName())
                        .year(effectiveYear)
                        .month(month)
                        .target(row == null ? code.getDefaultTarget() : row.getTargetValue())
                        .unit(row == null ? code.getUnit() : row.getUnit())
                        .explicit(row != null)
                        .build());
            }
        }
        result.sort(Comparator.comparing(KpiTargetResponse::getCode)
                .thenComparingInt(KpiTargetResponse::getMonth));
        return result;
    }

    public List<KpiTargetResponse> upsertAll(Integer companyId, List<KpiTargetRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "At least one target is required");
        }
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));

        List<KpiTargetResponse> result = new ArrayList<>(requests.size());
        for (KpiTargetRequest request : requests) {
            result.add(upsert(company, request));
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
        Instant now = Instant.now();
        for (KpiCode code : KpiCode.values()) {
            for (int month = 1; month <= 12; month++) {
                if (!existing.containsKey(key(code, month))) {
                    toCreate.add(KpiTarget.builder()
                            .company(company)
                            .code(code)
                            .year(effectiveYear)
                            .month(month)
                            .targetValue(code.getDefaultTarget())
                            .unit(code.getUnit())
                            .createdOn(now)
                            .updatedOn(now)
                            .build());
                }
            }
        }
        if (!toCreate.isEmpty()) {
            targetRepository.saveAll(toCreate);
        }
        return getTargets(companyId, effectiveYear);
    }

    private KpiTargetResponse upsert(Company company, KpiTargetRequest request) {
        KpiCode code = parseCode(request.getCode());
        int year = requireYear(request.getYear());
        int month = requireMonth(request.getMonth());
        double target = requireTarget(request.getTarget());

        KpiTarget row = targetRepository
                .findByCompany_IdAndCodeAndYearAndMonth(company.getId(), code, year, month)
                .orElseGet(() -> KpiTarget.builder()
                        .company(company)
                        .code(code)
                        .year(year)
                        .month(month)
                        .createdOn(Instant.now())
                        .build());
        row.setTargetValue(target);
        row.setUnit(request.getUnit() == null || request.getUnit().isBlank()
                ? code.getUnit()
                : request.getUnit().trim());
        row.setUpdatedOn(Instant.now());

        return toResponse(targetRepository.save(row), true);
    }

    private KpiTargetResponse toResponse(KpiTarget row, boolean explicit) {
        return KpiTargetResponse.builder()
                .id(row.getId())
                .code(row.getCode().name())
                .name(row.getCode().getDisplayName())
                .year(row.getYear())
                .month(row.getMonth())
                .target(row.getTargetValue())
                .unit(row.getUnit())
                .explicit(explicit)
                .build();
    }

    private String key(KpiCode code, int month) {
        return code.name() + ":" + month;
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
}
