package com.example.energier.server.service;

import com.example.energier.server.model.request.CreateUtilityCostRequest;
import com.example.energier.server.model.request.UpdateUtilityCostRequest;
import com.example.energier.server.model.responce.UtilityCostResponse;
import com.example.energier.server.model.responce.UtilityCostUnitsResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.UtilityCost;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.UtilityCostRepository;
import com.example.energier.server.repository.WaterMeterRepository;
import com.example.energier.server.persistence.WaterMeter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Monthly electricity / water / gas costs, scoped to the caller's company.
 * There is one cost per utility type per month.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class UtilityCostService {

    private static final Set<String> TYPES = Set.of("electricity", "water", "gas");
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;
    private static final String ELECTRICITY_UNIT = "kWh";
    /** Gas is billed by energy: cubic metres × heat value = kWh; ÷ 1000 = MWh. */
    private static final String GAS_UNIT = "MWh";
    private static final List<String> WATER_FALLBACK_UNITS = List.of("liters");

    private final UtilityCostRepository costRepository;
    private final CompanyRepository companyRepository;
    private final WaterMeterRepository waterMeterRepository;

    /** Optional type/year filters; both are applied in memory. */
    public List<UtilityCostResponse> getAll(Integer companyId, String type, Integer year) {
        String normalizedType = type == null ? null : normalizeType(type);
        Integer normalizedYear = year == null ? null : requireYear(year);

        return costRepository.findAllByCompany_IdOrderByYearDescMonthDescIdDesc(companyId).stream()
                .filter(cost -> normalizedType == null || normalizedType.equals(cost.getType()))
                .filter(cost -> normalizedYear == null || normalizedYear.equals(cost.getYear()))
                .map(this::toResponse)
                .toList();
    }

    public UtilityCostResponse getById(Integer companyId, Integer id) {
        return toResponse(findOrThrow(companyId, id));
    }

    /** Units the company can choose from, based on its existing meters. */
    public UtilityCostUnitsResponse getUnits(Integer companyId) {
        return UtilityCostUnitsResponse.builder()
                .electricity(List.of(ELECTRICITY_UNIT))
                .water(waterUnits(companyId))
                .gas(gasUnits(companyId))
                .build();
    }

    public UtilityCostResponse create(Integer companyId, CreateUtilityCostRequest request) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));

        String type = normalizeType(request.getType());
        Integer year = requireYear(request.getYear());
        Integer month = requireMonth(request.getMonth());
        BigDecimal unitPrice = requireUnitPrice(request.getUnitPrice());
        String unit = requireUnit(companyId, type, request.getUnit());
        Double heatValue = requireHeatValue(request.getHeatValue(), type);

        if (costRepository.existsByCompany_IdAndTypeAndYearAndMonth(companyId, type, year, month)) {
            throw duplicate(type, year, month);
        }

        UtilityCost cost = UtilityCost.builder()
                .company(company)
                .type(type)
                .year(year)
                .month(month)
                .unitPrice(unitPrice)
                .unit(unit)
                .heatValue(heatValue)
                .createdOn(Instant.now())
                .build();

        return toResponse(costRepository.save(cost));
    }

    public UtilityCostResponse update(Integer companyId, Integer id, UpdateUtilityCostRequest request) {
        UtilityCost cost = findOrThrow(companyId, id);
        boolean changed = false;
        boolean typeChanged = false;
        boolean heatValueProvided = request.getHeatValue() != null;

        if (request.getType() != null) {
            String newType = normalizeType(request.getType());
            typeChanged = !newType.equals(cost.getType());
            cost.setType(newType);
            changed = true;
        }
        if (request.getYear() != null) {
            cost.setYear(requireYear(request.getYear()));
            changed = true;
        }
        if (request.getMonth() != null) {
            cost.setMonth(requireMonth(request.getMonth()));
            changed = true;
        }
        if (request.getUnitPrice() != null) {
            cost.setUnitPrice(requireUnitPrice(request.getUnitPrice()));
            changed = true;
        }
        if (request.getUnit() != null) {
            cost.setUnit(requireUnit(companyId, cost.getType(), request.getUnit()));
            changed = true;
        } else if (typeChanged) {
            // The old unit may belong to another utility; pick the company's
            // single unit for the new type, or require the client to choose.
            cost.setUnit(requireUnit(companyId, cost.getType(), null));
            changed = true;
        }
        if (heatValueProvided) {
            cost.setHeatValue(request.getHeatValue());
            changed = true;
        }

        if (!changed) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No fields to update");
        }

        // Heat value is meaningful for gas only. Reject an explicit value on
        // another type; clear it automatically when a gas row changes type.
        if (heatValueProvided) {
            requireHeatValue(cost.getHeatValue(), cost.getType());
        } else if (!"gas".equals(cost.getType())) {
            cost.setHeatValue(null);
        } else if (cost.getHeatValue() != null && cost.getHeatValue() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "heatValue cannot be negative");
        }

        costRepository.findByCompany_IdAndTypeAndYearAndMonth(
                        companyId, cost.getType(), cost.getYear(), cost.getMonth())
                .filter(other -> !other.getId().equals(cost.getId()))
                .ifPresent(other -> {
                    throw duplicate(cost.getType(), cost.getYear(), cost.getMonth());
                });

        cost.setUpdatedOn(Instant.now());
        return toResponse(costRepository.save(cost));
    }

    public void delete(Integer companyId, Integer id) {
        costRepository.delete(findOrThrow(companyId, id));
    }

    /**
     * Creates or replaces the heat value of a gas month. Kept separate from the
     * general update so clearing the value is explicit: a null in a partial
     * update means "leave unchanged", while a null here means "clear".
     */
    public UtilityCostResponse setHeatValue(Integer companyId, Integer id, Double heatValue) {
        UtilityCost cost = findOrThrow(companyId, id);
        if (heatValue == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "heatValue is required");
        }
        if (!"gas".equals(cost.getType())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "heatValue is only valid for gas costs");
        }
        cost.setHeatValue(requireHeatValue(heatValue, cost.getType()));
        cost.setUpdatedOn(Instant.now());
        return toResponse(costRepository.save(cost));
    }

    /** Deletes the heat value but keeps the gas cost record. */
    public UtilityCostResponse clearHeatValue(Integer companyId, Integer id) {
        UtilityCost cost = findOrThrow(companyId, id);
        cost.setHeatValue(null);
        cost.setUpdatedOn(Instant.now());
        return toResponse(costRepository.save(cost));
    }

    private UtilityCost findOrThrow(Integer companyId, Integer id) {
        return costRepository.findByIdAndCompany_Id(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Utility cost with id " + id + " not found"));
    }

    private String normalizeType(String type) {
        String normalized = type == null ? "" : type.trim().toLowerCase();
        if (!TYPES.contains(normalized)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "type must be one of: electricity, water, gas");
        }
        return normalized;
    }

    private Integer requireYear(Integer year) {
        if (year == null || year < MIN_YEAR || year > MAX_YEAR) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "year must be between " + MIN_YEAR + " and " + MAX_YEAR);
        }
        return year;
    }

    private Integer requireMonth(Integer month) {
        if (month == null || month < 1 || month > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "month must be between 1 and 12");
        }
        return month;
    }

    private BigDecimal requireUnitPrice(BigDecimal unitPrice) {
        if (unitPrice == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unitPrice is required");
        }
        if (unitPrice.compareTo(BigDecimal.ZERO) < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unitPrice cannot be negative");
        }
        return unitPrice.setScale(4, RoundingMode.HALF_UP);
    }

    /**
     * Unit the price applies to. It must be one of the units already used by
     * the company's meters for this utility; arbitrary units are rejected.
     */
    private String requireUnit(Integer companyId, String type, String unit) {
        if ("gas".equals(type)) {
            return requireGasUnit(unit);
        }

        List<String> allowed = allowedUnits(companyId, type);
        String normalized = unit == null ? "" : unit.trim();

        if (normalized.isEmpty()) {
            if (allowed.size() == 1) {
                return allowed.get(0);
            }
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "unit is required; allowed units: " + String.join(", ", allowed));
        }

        for (String candidate : allowed) {
            if (candidate.equalsIgnoreCase(normalized)) {
                return candidate;
            }
        }

        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "unit must be one of: " + String.join(", ", allowed));
    }

    /** Units already configured on the company's meters for each utility. */
    private List<String> allowedUnits(Integer companyId, String type) {
        return switch (type) {
            case "electricity" -> List.of(ELECTRICITY_UNIT);
            case "water" -> waterUnits(companyId);
            case "gas" -> List.of(GAS_UNIT);
            default -> List.of();
        };
    }

    /**
     * Gas is billed per MWh. Accept the common spellings of the unit so a
     * client sending "mW" or "MWh" stores the canonical "MWh".
     */
    private String requireGasUnit(String unit) {
        String normalized = unit == null ? "" : unit.trim();
        if (normalized.isEmpty()
                || "mwh".equalsIgnoreCase(normalized)
                || "mw".equalsIgnoreCase(normalized)) {
            return GAS_UNIT;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "unit must be: " + GAS_UNIT);
    }

    private List<String> waterUnits(Integer companyId) {
        return distinctUnits(
                waterMeterRepository.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                        .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                        .filter(meter -> "active".equalsIgnoreCase(meter.getStatus()))
                        .map(WaterMeter::getUnit)
                        .toList(),
                WATER_FALLBACK_UNITS);
    }

    private List<String> gasUnits(Integer companyId) {
        return List.of(GAS_UNIT);
    }

    private List<String> distinctUnits(List<String> units, List<String> fallback) {
        List<String> distinct = units.stream()
                .filter(unit -> unit != null && !unit.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        return distinct.isEmpty() ? fallback : distinct;
    }

    /** Heat value is only valid on gas rows; null is allowed for every type. */
    private Double requireHeatValue(Double heatValue, String type) {
        if (heatValue == null) {
            return null;
        }
        if (!"gas".equals(type)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "heatValue is only valid for gas costs");
        }
        if (heatValue < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "heatValue cannot be negative");
        }
        return heatValue;
    }

    private ResponseStatusException duplicate(String type, Integer year, Integer month) {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "A " + type + " cost for " + year + "-" + String.format("%02d", month)
                        + " already exists");
    }

    private UtilityCostResponse toResponse(UtilityCost cost) {
        return UtilityCostResponse.builder()
                .id(cost.getId())
                .type(cost.getType())
                .year(cost.getYear())
                .month(cost.getMonth())
                .unitPrice(cost.getUnitPrice())
                .unit(cost.getUnit())
                .heatValue(cost.getHeatValue())
                .createdOn(cost.getCreatedOn())
                .updatedOn(cost.getUpdatedOn())
                .build();
    }
}
