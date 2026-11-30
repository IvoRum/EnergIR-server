package com.example.energier.server.service;

import com.example.energier.server.model.request.CreateGasGroupRequest;
import com.example.energier.server.model.request.CreateGasMeterRequest;
import com.example.energier.server.model.request.CreateGasReadingRequest;
import com.example.energier.server.model.request.UpdateGasGroupRequest;
import com.example.energier.server.model.request.UpdateGasMeterRequest;
import com.example.energier.server.model.request.UpdateGasReadingRequest;
import com.example.energier.server.model.responce.GasGroupResponse;
import com.example.energier.server.model.responce.GasMeterResponse;
import com.example.energier.server.model.responce.GasReadingResponse;
import com.example.energier.server.model.responce.GasTotalEnergyResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.GasGroup;
import com.example.energier.server.persistence.GasMeter;
import com.example.energier.server.persistence.GasReading;
import com.example.energier.server.persistence.UtilityCost;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.GasGroupRepository;
import com.example.energier.server.repository.GasMeterRepository;
import com.example.energier.server.repository.GasReadingRepository;
import com.example.energier.server.repository.UtilityCostRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional
@RequiredArgsConstructor
public class GasService {

    private final GasMeterRepository meterRepository;
    private final GasGroupRepository groupRepository;
    private final GasReadingRepository readingRepository;
    private final CompanyRepository companyRepository;
    private final UtilityCostRepository utilityCostRepository;

    public List<GasMeterResponse> getAll(Integer companyId) {
        return getAll(companyId, false);
    }

    /** archived=true lists the archived meters instead of the active ones. */
    public List<GasMeterResponse> getAll(Integer companyId, boolean archived) {
        return meterRepository.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> Boolean.TRUE.equals(meter.getArchived()) == archived)
                .map(this::toResponse)
                .toList();
    }

    /** Soft delete / restore. Archiving keeps the readings intact. */
    public GasMeterResponse setArchived(Integer companyId, Integer id, boolean archived) {
        GasMeter meter = findMeter(companyId, id);
        meter.setArchived(archived);
        return toResponse(meterRepository.save(meter));
    }

    public GasMeterResponse getById(Integer companyId, Integer id) {
        return toResponse(findMeter(companyId, id));
    }

    /**
     * Monthly gas energy and cost, plus the last seven days in MWh.
     *
     * <p>Readings are volumes (m³). The heat value is kWh/m³, so
     * {@code energy (kWh) = cubicMeters × heatValue} and the MWh total is that
     * value divided by 1000. The monthly MWh is multiplied by the gas row's
     * unit price (per MWh).</p>
     *
     * @param year  calendar year, or null for the current year
     * @param month 1..12, or null for the current month
     */
    public GasTotalEnergyResponse getTotalEnergy(Integer companyId, Integer year, Integer month) {
        LocalDate today = LocalDate.now();
        int effectiveYear = year == null ? today.getYear() : requireYear(year);
        int effectiveMonth = month == null ? today.getMonthValue() : requireMonth(month);
        ZoneId zone = ZoneId.systemDefault();

        LocalDate firstDay = LocalDate.of(effectiveYear, effectiveMonth, 1);
        LocalDate lastDay = firstDay.withDayOfMonth(firstDay.lengthOfMonth());
        Instant monthFrom = firstDay.atStartOfDay(zone).toInstant();
        Instant monthTo = lastDay.plusDays(1).atStartOfDay(zone).toInstant();

        List<GasMeter> meters = meterRepository.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();

        double monthlyCubicMeters = 0.0;
        int contributing = 0;
        for (GasMeter meter : meters) {
            List<GasReading> readings = readingRepository
                    .findByMeter_IdAndRecordedOnGreaterThanEqualAndRecordedOnLessThanOrderByRecordedOnAsc(
                            meter.getId(), monthFrom, monthTo);
            if (!readings.isEmpty()) {
                contributing++;
            }
            for (GasReading reading : readings) {
                monthlyCubicMeters += reading.getValue();
            }
        }

        UtilityCost gasCost = utilityCostRepository
                .findByCompany_IdAndTypeAndYearAndMonth(
                        companyId, "gas", effectiveYear, effectiveMonth)
                .orElse(null);
        Double heatValue = gasCost == null ? null : gasCost.getHeatValue();
        Double monthlyMwh = heatValue == null
                ? null
                : round(monthlyCubicMeters * heatValue / 1000.0, 3);

        // Last seven days, ending today, in MWh.
        LocalDate weekStart = today.minusDays(6);
        Instant weekFrom = weekStart.atStartOfDay(zone).toInstant();
        Instant weekTo = today.plusDays(1).atStartOfDay(zone).toInstant();

        Map<LocalDate, Double> byDay = new LinkedHashMap<>();
        for (int day = 0; day < 7; day++) {
            byDay.put(weekStart.plusDays(day), 0.0);
        }

        for (GasMeter meter : meters) {
            List<GasReading> readings = readingRepository
                    .findByMeter_IdAndRecordedOnGreaterThanEqualAndRecordedOnLessThanOrderByRecordedOnAsc(
                            meter.getId(), weekFrom, weekTo);
            for (GasReading reading : readings) {
                LocalDate day = reading.getRecordedOn().atZone(zone).toLocalDate();
                byDay.merge(day, reading.getValue(), Double::sum);
            }
        }

        List<GasTotalEnergyResponse.WeeklyUsage> weekly = new ArrayList<>(7);
        List<Double> weeklyUsageMwh = new ArrayList<>(7);
        List<Double> weeklyUsageCubicMeters = new ArrayList<>(7);
        for (Map.Entry<LocalDate, Double> entry : byDay.entrySet()) {
            double cubicMeters = entry.getValue();
            Double mwh = heatValue == null
                    ? null
                    : round(cubicMeters * heatValue / 1000.0, 3);
            weekly.add(GasTotalEnergyResponse.WeeklyUsage.builder()
                    .date(entry.getKey().toString())
                    .cubicMeters(cubicMeters)
                    .mwh(mwh)
                    .build());
            weeklyUsageMwh.add(mwh);
            weeklyUsageCubicMeters.add(cubicMeters);
        }

        BigDecimal unitPrice = gasCost == null ? null : gasCost.getUnitPrice();
        BigDecimal cost = (monthlyMwh == null || unitPrice == null)
                ? null
                : BigDecimal.valueOf(monthlyMwh).multiply(unitPrice).setScale(2, RoundingMode.HALF_UP);

        return GasTotalEnergyResponse.builder()
                .year(effectiveYear)
                .month(effectiveMonth)
                .unit("MWh")
                .heatValue(heatValue)
                .meterCount(contributing)
                .monthlyTotalCubicMeters(monthlyCubicMeters)
                .monthlyTotalMwh(monthlyMwh)
                .weeklyUsageMwh(weeklyUsageMwh)
                .weeklyUsageCubicMeters(weeklyUsageCubicMeters)
                .weekly(weekly)
                .unitPrice(unitPrice)
                .cost(cost)
                .build();
    }

    private int requireYear(Integer year) {
        if (year < 1900 || year > 2100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "year must be between 1900 and 2100");
        }
        return year;
    }

    private int requireMonth(Integer month) {
        if (month < 1 || month > 12) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "month must be between 1 and 12");
        }
        return month;
    }

    private double round(double value, int decimals) {
        return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }

    public GasMeterResponse create(Integer companyId, CreateGasMeterRequest request) {
        Company company = findCompany(companyId);

        GasMeter meter = GasMeter.builder()
                .company(company)
                .group(resolveGroup(companyId, request.getGroupId()))
                .name(requireText(request.getName(), "Meter name"))
                .description(trimToNull(request.getDescription()))
                .location(trimToNull(request.getLocation()))
                .unit(defaultIfBlank(request.getUnit(), "cubic_meters"))
                .status("active")
                .manufacturer(trimToNull(request.getManufacturer()))
                .installDate(parseDate(request.getInstallDate()))
                .currentValue(request.getCurrentValue() != null ? request.getCurrentValue() : 0)
                .createdOn(Instant.now())
                .build();

        return toResponse(meterRepository.save(meter));
    }

    public GasMeterResponse update(Integer companyId, Integer id, UpdateGasMeterRequest request) {
        GasMeter meter = findMeter(companyId, id);
        boolean changed = false;

        if (request.getName() != null) {
            meter.setName(requireText(request.getName(), "Meter name"));
            changed = true;
        }
        if (request.getDescription() != null) {
            meter.setDescription(trimToNull(request.getDescription()));
            changed = true;
        }
        if (request.getLocation() != null) {
            meter.setLocation(trimToNull(request.getLocation()));
            changed = true;
        }
        if (request.getGroupId() != null) {
            meter.setGroup(resolveGroup(companyId, request.getGroupId()));
            changed = true;
        }
        if (request.getUnit() != null) {
            meter.setUnit(defaultIfBlank(request.getUnit(), "cubic_meters"));
            changed = true;
        }
        if (request.getStatus() != null) {
            meter.setStatus(defaultIfBlank(request.getStatus(), "active"));
            changed = true;
        }
        if (request.getManufacturer() != null) {
            meter.setManufacturer(trimToNull(request.getManufacturer()));
            changed = true;
        }
        if (request.getInstallDate() != null) {
            meter.setInstallDate(parseDate(request.getInstallDate()));
            changed = true;
        }
        if (request.getCurrentValue() != null) {
            meter.setCurrentValue(request.getCurrentValue());
            changed = true;
        }

        if (!changed) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No fields to update");
        }

        return toResponse(meterRepository.save(meter));
    }

    public void delete(Integer companyId, Integer id) {
        GasMeter meter = findMeter(companyId, id);
        readingRepository.deleteAllByMeter_Id(meter.getId());
        meterRepository.delete(meter);
    }

    public List<GasGroupResponse> getGroups(Integer companyId) {
        return groupRepository.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .map(this::toGroupResponse)
                .toList();
    }

    public GasGroupResponse createGroup(Integer companyId, CreateGasGroupRequest request) {
        Company company = findCompany(companyId);

        GasGroup group = GasGroup.builder()
                .company(company)
                .name(requireText(request.getName(), "Group name"))
                .description(trimToNull(request.getDescription()))
                .color(defaultIfBlank(request.getColor(), "#f97316"))
                .createdOn(Instant.now())
                .build();

        return toGroupResponse(groupRepository.save(group));
    }

    public void deleteGroup(Integer companyId, Integer id) {
        GasGroup group = groupRepository.findByIdAndCompany_Id(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Gas group not found"));

        // Detach meters first so the group can be removed without deleting them.
        for (GasMeter meter : meterRepository.findAllByCompany_IdOrderByIdAsc(companyId)) {
            if (meter.getGroup() != null && meter.getGroup().getId().equals(id)) {
                meter.setGroup(null);
                meterRepository.save(meter);
            }
        }

        groupRepository.delete(group);
    }

    public GasMeterResponse addReading(Integer companyId, Integer meterId, CreateGasReadingRequest request) {
        GasMeter meter = findMeter(companyId, meterId);

        if (request.getValue() == null || request.getValue() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reading value must be greater than zero");
        }

        Instant recordedOn = parseInstant(request.getDate(), request.getTime());

        GasReading reading = GasReading.builder()
                .meter(meter)
                .value(request.getValue())
                .recordedOn(recordedOn)
                .createdOn(Instant.now())
                .build();
        readingRepository.save(reading);

        meter.setCurrentValue(meter.getCurrentValue() + request.getValue());
        meter.setLastUpdated(recordedOn);
        meter.setStatus("active");
        meterRepository.save(meter);

        return toResponse(meter);
    }

    public void deleteReading(Integer companyId, Integer meterId, Long readingId) {
        GasMeter meter = findMeter(companyId, meterId);
        GasReading reading = readingRepository.findByIdAndMeter_Id(readingId, meter.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Gas reading not found"));

        readingRepository.delete(reading);
        meter.setCurrentValue(Math.max(0, meter.getCurrentValue() - reading.getValue()));
        meterRepository.save(meter);
    }

    /** Edits a stored reading and keeps the meter's running total in step. */
    public GasMeterResponse updateReading(
            Integer companyId,
            Integer meterId,
            Long readingId,
            UpdateGasReadingRequest request
    ) {
        GasMeter meter = findMeter(companyId, meterId);
        GasReading reading = readingRepository.findByIdAndMeter_Id(readingId, meter.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Gas reading not found"));

        double previous = reading.getValue();
        double updated = request.getValue() != null ? request.getValue() : previous;
        if (updated <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reading value must be greater than zero");
        }

        if (request.getDate() != null || request.getTime() != null) {
            String date = (request.getDate() == null || request.getDate().isBlank())
                    ? reading.getRecordedOn().atZone(ZoneId.systemDefault()).toLocalDate().toString()
                    : request.getDate();
            reading.setRecordedOn(parseInstant(date, request.getTime()));
        }
        reading.setValue(updated);
        readingRepository.save(reading);

        meter.setCurrentValue(Math.max(0, meter.getCurrentValue() + (updated - previous)));
        readingRepository.findByMeter_IdOrderByRecordedOnDesc(meter.getId()).stream().findFirst()
                .ifPresent(latest -> meter.setLastUpdated(latest.getRecordedOn()));
        meterRepository.save(meter);

        return toResponse(meter);
    }

    public GasGroupResponse updateGroup(Integer companyId, Integer id, UpdateGasGroupRequest request) {
        GasGroup group = groupRepository.findByIdAndCompany_Id(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Gas group not found"));

        if (request.getName() != null) group.setName(requireText(request.getName(), "Group name"));
        if (request.getDescription() != null) group.setDescription(trimToNull(request.getDescription()));
        if (request.getColor() != null) group.setColor(defaultIfBlank(request.getColor(), group.getColor()));

        return toGroupResponse(groupRepository.save(group));
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private Company findCompany(Integer companyId) {
        return companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));
    }

    private GasMeter findMeter(Integer companyId, Integer id) {
        return meterRepository.findByIdAndCompany_Id(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Gas meter with id " + id + " not found"));
    }

    private GasGroup resolveGroup(Integer companyId, Integer groupId) {
        if (groupId == null || groupId <= 0) return null;
        return groupRepository.findByIdAndCompany_Id(groupId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Gas group not found"));
    }

    private Instant parseInstant(String date, String time) {
        if (date == null || date.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Date is required");
        }
        try {
            LocalDate localDate = LocalDate.parse(date);
            LocalTime localTime = (time == null || time.isBlank())
                    ? LocalTime.now()
                    : LocalTime.parse(time);
            return localDate.atTime(localTime).atZone(ZoneId.systemDefault()).toInstant();
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid date or time");
        }
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid install date");
        }
    }

    private String requireText(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String relativeTime(Instant instant) {
        if (instant == null) return "No readings";
        long minutes = ChronoUnit.MINUTES.between(instant, Instant.now());
        if (minutes < 1) return "just now";
        if (minutes < 60) return minutes + " min ago";
        long hours = minutes / 60;
        if (hours < 24) return hours + (hours == 1 ? " hour ago" : " hours ago");
        long days = hours / 24;
        if (days < 30) return days + (days == 1 ? " day ago" : " days ago");
        return instant.atZone(ZoneId.systemDefault()).toLocalDate().toString();
    }

    private GasMeterResponse toResponse(GasMeter meter) {
        List<GasReading> readings =
                readingRepository.findByMeter_IdOrderByRecordedOnDesc(meter.getId());

        ZoneId zone = ZoneId.systemDefault();
        Instant now = Instant.now();

        double monthlyTotal = readings.stream()
                .filter(r -> !r.getRecordedOn().isBefore(now.minus(30, ChronoUnit.DAYS)))
                .mapToDouble(GasReading::getValue)
                .sum();

        List<Double> weeklyUsage = new ArrayList<>(Collections.nCopies(7, 0.0));
        LocalDate today = LocalDate.now(zone);
        for (GasReading reading : readings) {
            LocalDate day = reading.getRecordedOn().atZone(zone).toLocalDate();
            long daysAgo = ChronoUnit.DAYS.between(day, today);
            if (daysAgo >= 0 && daysAgo < 7) {
                int index = 6 - (int) daysAgo;
                weeklyUsage.set(index, weeklyUsage.get(index) + reading.getValue());
            }
        }

        String installDate = meter.getInstallDate() != null
                ? meter.getInstallDate().toString()
                : meter.getCreatedOn().atZone(zone).toLocalDate().toString();

        return GasMeterResponse.builder()
                .id(meter.getId())
                .archived(Boolean.TRUE.equals(meter.getArchived()))
                .name(meter.getName())
                .description(meter.getDescription())
                .location(meter.getLocation())
                .status(meter.getStatus())
                .groupId(meter.getGroup() != null ? meter.getGroup().getId() : null)
                .currentValue(meter.getCurrentValue())
                .unit(meter.getUnit())
                .lastUpdated(relativeTime(meter.getLastUpdated()))
                .weeklyUsage(weeklyUsage)
                .monthlyTotal(monthlyTotal)
                .dailyAverage(monthlyTotal / 30.0)
                .installDate(installDate)
                .manufacturer(meter.getManufacturer())
                .readings(readings.stream()
                        .map(reading -> toReadingResponse(reading, meter.getUnit()))
                        .toList())
                .build();
    }

    private GasReadingResponse toReadingResponse(GasReading reading, String meterUnit) {
        ZonedDateTime zoned = reading.getRecordedOn().atZone(ZoneId.systemDefault());
        return GasReadingResponse.builder()
                .id(reading.getId())
                .meterId(reading.getMeter().getId())
                .value(reading.getValue())
                .unit(meterUnit)
                .date(zoned.toLocalDate().toString())
                .timestamp(reading.getRecordedOn().toEpochMilli())
                .build();
    }

    private GasGroupResponse toGroupResponse(GasGroup group) {
        return GasGroupResponse.builder()
                .id(group.getId())
                .name(group.getName())
                .description(group.getDescription())
                .color(group.getColor())
                .build();
    }
}
