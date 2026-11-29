package com.example.energier.server.service;

import com.example.energier.server.model.request.CreateElectricMeterRequest;
import com.example.energier.server.model.request.UpdateElectricMeterRequest;
import com.example.energier.server.model.responce.ElectricMeterEnergyReadingResponse;
import com.example.energier.server.model.responce.ElectricMeterEnergyUsageResponse;
import com.example.energier.server.model.responce.ElectricMeterResponse;
import com.example.energier.server.model.responce.ElectricMeterTotalEnergyResponse;
import com.example.energier.server.model.responce.WeeklyConsumptionResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.persistence.ElectricMeterEnergyUsageData;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@Transactional
@RequiredArgsConstructor
public class ElectricMeterService {

    private final ElectricMeterRepository electricMeterRepository;
    private final ElectricMeterEnergyReadingRepository readingRepository;
    private final CompanyRepository companyRepository;
    private final ElectricMeterEnergyUsageService usageService;

    /** All meters belonging to a company. */
    public List<ElectricMeterResponse> getAll(Integer companyId) {
        return getAll(companyId, false);
    }

    /** archived=true lists the archived meters instead of the active ones. */
    public List<ElectricMeterResponse> getAll(Integer companyId, boolean archived) {
        return electricMeterRepository.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> Boolean.TRUE.equals(meter.getArchived()) == archived)
                .map(this::toResponse)
                .toList();
    }

    /**
     * Soft delete / restore. Independent of `active`: a meter can be archived
     * (hidden) while still recording, and restored later with its history.
     */
    public ElectricMeterResponse setArchived(Integer companyId, Integer id, boolean archived) {
        ElectricMeter meter = findOrThrow(companyId, id);
        meter.setArchived(archived);
        return toResponse(electricMeterRepository.save(meter));
    }

    public ElectricMeterResponse getById(Integer companyId, Integer id) {
        return toResponse(findOrThrow(companyId, id));
    }

    /**
     * Total electric usage for the company.
     *
     * <p>If the company has a main meter (and it is not archived), its latest
     * usage is the total. Otherwise the latest usage of every active meter is
     * summed. Coefficients are already applied by the usage service.</p>
     */
    public ElectricMeterTotalEnergyResponse getTotalEnergy(Integer companyId) {
        List<ElectricMeter> meters = electricMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();

        ElectricMeter main = meters.stream()
                .filter(meter -> Boolean.TRUE.equals(meter.getMain()))
                .findFirst()
                .orElse(null);

        if (main != null) {
            ElectricMeterEnergyUsageData usage = latestUsage(main);
            return ElectricMeterTotalEnergyResponse.builder()
                    .meterId(main.getId())
                    .source("main")
                    .meterCount(usage == null ? 0 : 1)
                    .lastReadingOn(usage == null ? null : usage.getCreatedOn())
                    .usage(usage == null
                            ? zeroUsage()
                            : usageService.toResponse(usage))
                    .build();
        }

        ElectricMeterEnergyUsageResponse total = zeroUsage();
        int contributing = 0;
        Instant lastReadingOn = null;

        for (ElectricMeter meter : meters) {
            ElectricMeterEnergyUsageData usage = latestUsage(meter);
            if (usage == null) {
                continue;
            }
            contributing++;
            add(total, usageService.toResponse(usage));
            if (lastReadingOn == null || usage.getCreatedOn().isAfter(lastReadingOn)) {
                lastReadingOn = usage.getCreatedOn();
            }
        }

        return ElectricMeterTotalEnergyResponse.builder()
                .meterId(null)
                .source("sum")
                .meterCount(contributing)
                .lastReadingOn(lastReadingOn)
                .usage(total)
                .build();
    }

    /** Latest reading's usage row for a meter, or null when it has no readings. */
    private ElectricMeterEnergyUsageData latestUsage(ElectricMeter meter) {
        return readingRepository.findFirstByMeter_IdOrderByCreatedOnDesc(meter.getId())
                .map(usageService::getOrCompute)
                .orElse(null);
    }

    private ElectricMeterEnergyUsageResponse zeroUsage() {
        return ElectricMeterEnergyUsageResponse.builder().build();
    }

    private void add(ElectricMeterEnergyUsageResponse total, ElectricMeterEnergyUsageResponse usage) {
        total.setTotalActiveEnergyImportTariff1(
                total.getTotalActiveEnergyImportTariff1() + usage.getTotalActiveEnergyImportTariff1());
        total.setTotalActiveEnergyImportTariff2(
                total.getTotalActiveEnergyImportTariff2() + usage.getTotalActiveEnergyImportTariff2());
        total.setTotalActiveEnergyExportTariff1(
                total.getTotalActiveEnergyExportTariff1() + usage.getTotalActiveEnergyExportTariff1());
        total.setTotalActiveEnergyExportTariff2(
                total.getTotalActiveEnergyExportTariff2() + usage.getTotalActiveEnergyExportTariff2());
        total.setTotalReactiveEnergyImportTariff1(
                total.getTotalReactiveEnergyImportTariff1() + usage.getTotalReactiveEnergyImportTariff1());
        total.setTotalReactiveEnergyImportTariff2(
                total.getTotalReactiveEnergyImportTariff2() + usage.getTotalReactiveEnergyImportTariff2());
        total.setTotalReactiveEnergyExportTariff1(
                total.getTotalReactiveEnergyExportTariff1() + usage.getTotalReactiveEnergyExportTariff1());
        total.setTotalReactiveEnergyExportTariff2(
                total.getTotalReactiveEnergyExportTariff2() + usage.getTotalReactiveEnergyExportTariff2());
        total.setTotalApparentEnergyTariff1(
                total.getTotalApparentEnergyTariff1() + usage.getTotalApparentEnergyTariff1());
        total.setTotalApparentEnergyTariff2(
                total.getTotalApparentEnergyTariff2() + usage.getTotalApparentEnergyTariff2());
    }

    /** Creates a meter under the caller's company (idempotent per edge meter). */
    public ElectricMeterResponse create(Integer companyId, CreateElectricMeterRequest request) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));

        var existing = electricMeterRepository
                .findByCompany_IdAndEdgeIdAndEdgeMeterId(companyId, request.getEdgeId(), request.getEdgeMeterId());
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        boolean main = Boolean.TRUE.equals(request.getMain());
        if (main) {
            clearMain(companyId, null);
        }

        ElectricMeter meter = ElectricMeter.builder()
                .company(company)
                .edgeId(request.getEdgeId())
                .edgeMeterId(request.getEdgeMeterId())
                .address(request.getAddress())
                .name(request.getName())
                .manufacturer(request.getManufacturer())
                .model(request.getModel())
                .active(true)
                .main(main)
                .createdOn(Instant.now())
                .build();

        return toResponse(electricMeterRepository.save(meter));
    }

    public ElectricMeterResponse update(Integer companyId, Integer id, UpdateElectricMeterRequest request) {
        ElectricMeter meter = findOrThrow(companyId, id);
        boolean changed = false;

        if (request.getName() != null) {
            meter.setName(request.getName());
            changed = true;
        }
        if (request.getAddress() != null) {
            meter.setAddress(request.getAddress());
            changed = true;
        }
        if (request.getManufacturer() != null) {
            meter.setManufacturer(request.getManufacturer());
            changed = true;
        }
        if (request.getModel() != null) {
            meter.setModel(request.getModel());
            changed = true;
        }
        if (request.getActive() != null) {
            meter.setActive(request.getActive());
            changed = true;
        }
        if (request.getMain() != null) {
            if (request.getMain()) {
                clearMain(companyId, meter.getId());
            }
            meter.setMain(request.getMain());
            changed = true;
        }

        if (!changed) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No fields to update");
        }

        return toResponse(electricMeterRepository.save(meter));
    }

    /** Adds or edits the meter's usage coefficient. */
    public ElectricMeterResponse setCoefficient(Integer companyId, Integer id, Double coefficient) {
        if (coefficient == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Coefficient is required");
        }
        if (!Double.isFinite(coefficient) || coefficient <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Coefficient must be a number greater than zero");
        }

        ElectricMeter meter = findOrThrow(companyId, id);
        meter.setCoefficient(coefficient);
        return toResponse(electricMeterRepository.save(meter));
    }

    /** Removes the meter's coefficient, so usage is returned unchanged. */
    public ElectricMeterResponse clearCoefficient(Integer companyId, Integer id) {
        ElectricMeter meter = findOrThrow(companyId, id);
        meter.setCoefficient(null);
        return toResponse(electricMeterRepository.save(meter));
    }

    /** Clears the main flag on every other meter of the company. */
    private void clearMain(Integer companyId, Integer exceptId) {
        electricMeterRepository.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> exceptId == null || !exceptId.equals(meter.getId()))
                .filter(meter -> Boolean.TRUE.equals(meter.getMain()))
                .forEach(meter -> meter.setMain(false));
    }

    private ElectricMeter findOrThrow(Integer companyId, Integer id) {
        return electricMeterRepository.findByIdAndCompany_Id(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Meter with id " + id + " not found"));
    }

    public void delete(Integer companyId, Integer id) {
        ElectricMeter meter = findOrThrow(companyId, id);
        usageService.deleteForMeter(meter.getId());
        readingRepository.deleteAllByMeter_Id(meter.getId());
        electricMeterRepository.delete(meter);
    }

    private ElectricMeterResponse toResponse(ElectricMeter meter) {
        List<ElectricMeterEnergyReading> readings =
                readingRepository.findByMeter_IdOrderByCreatedOnAsc(meter.getId());
        ElectricMeterEnergyReading latest = readings.isEmpty() ? null : readings.get(readings.size() - 1);
        Trend trend = calculateTrend(readings, meter);

        return ElectricMeterResponse.builder()
                .id(meter.getId())
                .archived(Boolean.TRUE.equals(meter.getArchived()))
                .edgeId(meter.getEdgeId())
                .edgeMeterId(meter.getEdgeMeterId())
                .address(meter.getAddress())
                .name(meter.getName())
                .manufacturer(meter.getManufacturer())
                .model(meter.getModel())
                .active(meter.isActive())
                .main(Boolean.TRUE.equals(meter.getMain()))
                .coefficient(meter.getCoefficient())
                .createdOn(meter.getCreatedOn())
                .latestReading(latest != null ? toReadingResponse(latest) : null)
                .dailyAverage(trend.dailyAverage())
                .weeklyConsumption(trend.weekly())
                .build();
    }

    private Trend calculateTrend(List<ElectricMeterEnergyReading> readings, ElectricMeter meter) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        double[] weekly = new double[7];
        double last30Days = 0.0;

        for (int i = 1; i < readings.size(); i++) {
            ElectricMeterEnergyReading previous = readings.get(i - 1);
            ElectricMeterEnergyReading current = readings.get(i);

            double previousTotal = previous.getTotalActiveEnergyImportTariff1()
                    + previous.getTotalActiveEnergyImportTariff2();
            double currentTotal = current.getTotalActiveEnergyImportTariff1()
                    + current.getTotalActiveEnergyImportTariff2();
            double delta = currentTotal - previousTotal;
            // A lower reading is a meter reset or a manual correction; do not chart a negative bar.
            if (delta < 0) delta = 0;

            LocalDate date = current.getCreatedOn().atZone(zone).toLocalDate();
            long daysAgo = ChronoUnit.DAYS.between(date, today);
            if (daysAgo >= 0 && daysAgo < 7) {
                weekly[6 - (int) daysAgo] += delta;
            }
            if (daysAgo >= 0 && daysAgo < 30) {
                last30Days += delta;
            }
        }

        List<WeeklyConsumptionResponse> weeklyResponse = new ArrayList<>(7);
        for (int i = 0; i < 7; i++) {
            LocalDate date = today.minusDays(6 - i);
            weeklyResponse.add(WeeklyConsumptionResponse.builder()
                    .day(date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.ENGLISH))
                    .date(date.toString())
                    .consumption(meter.applyCoefficient(weekly[i]))
                    .build());
        }

        return new Trend(meter.applyCoefficient(last30Days / 30.0), weeklyResponse);
    }

    private record Trend(double dailyAverage, List<WeeklyConsumptionResponse> weekly) {
    }

    private ElectricMeterEnergyReadingResponse toReadingResponse(ElectricMeterEnergyReading reading) {
        return ElectricMeterEnergyReadingResponse.builder()
                .id(reading.getId())
                .meterId(reading.getMeter().getId())
                .totalActiveEnergyImportTariff1(reading.getTotalActiveEnergyImportTariff1())
                .totalActiveEnergyImportTariff2(reading.getTotalActiveEnergyImportTariff2())
                .totalActiveEnergyExportTariff1(reading.getTotalActiveEnergyExportTariff1())
                .totalActiveEnergyExportTariff2(reading.getTotalActiveEnergyExportTariff2())
                .totalReactiveEnergyImportTariff1(reading.getTotalReactiveEnergyImportTariff1())
                .totalReactiveEnergyImportTariff2(reading.getTotalReactiveEnergyImportTariff2())
                .totalReactiveEnergyExportTariff1(reading.getTotalReactiveEnergyExportTariff1())
                .totalReactiveEnergyExportTariff2(reading.getTotalReactiveEnergyExportTariff2())
                .totalApparentEnergyTariff1(reading.getTotalApparentEnergyTariff1())
                .totalApparentEnergyTariff2(reading.getTotalApparentEnergyTariff2())
                .createdOn(reading.getCreatedOn())
                .usage(usageService.toResponse(usageService.getOrCompute(reading)))
                .build();
    }
}
