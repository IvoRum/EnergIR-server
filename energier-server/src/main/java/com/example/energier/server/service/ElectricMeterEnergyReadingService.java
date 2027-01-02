package com.example.energier.server.service;

import com.example.energier.server.model.request.CreateElectricMeterEnergyReadingRequest;
import com.example.energier.server.model.request.CreateMeterReadingRequest;
import com.example.energier.server.model.request.UpdateElectricMeterEnergyReadingRequest;
import com.example.energier.server.model.responce.ElectricMeterEnergyReadingResponse;
import com.example.energier.server.model.responce.PagedResponse;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.persistence.ElectricMeterEnergyUsageData;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.DeviceRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Service
@Transactional
@RequiredArgsConstructor
public class ElectricMeterEnergyReadingService {

    /** Every energy counter column is stored in watts; the UI shows kWh. */
    private static final double STORED_UNITS_PER_KWH = 1000.0;

    private final ElectricMeterEnergyReadingRepository readingRepository;
    private final ElectricMeterRepository meterRepository;
    private final DeviceRepository deviceRepository;
    private final ElectricMeterEnergyUsageService usageService;

    public ElectricMeterEnergyReadingResponse create(Integer companyId, CreateElectricMeterEnergyReadingRequest request) {
        ElectricMeter meter = meterRepository.findByCompany_IdAndEdgeIdAndEdgeMeterId(companyId, request.getEdgeId(), request.getEdgeMeterId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Meter not found"));

        double[] counters = { request.getTotalActiveEnergyImportTariff1(), request.getTotalActiveEnergyImportTariff2(),
                request.getTotalActiveEnergyExportTariff1(), request.getTotalActiveEnergyExportTariff2(),
                request.getTotalReactiveEnergyImportTariff1(), request.getTotalReactiveEnergyImportTariff2(),
                request.getTotalReactiveEnergyExportTariff1(), request.getTotalReactiveEnergyExportTariff2(),
                request.getTotalApparentEnergyTariff1(), request.getTotalApparentEnergyTariff2() };
        for (double value : counters) {
            if (!Double.isFinite(value) || value < 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Counters must be finite and non-negative");
            }
        }

        Instant createdOn = request.getCreatedOn() != null ? request.getCreatedOn() : Instant.now();

        // Uploading a reading proves the device is alive.
        touchDevice(meter);

        var existing = readingRepository.findByMeter_IdAndCreatedOn(meter.getId(), createdOn);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        ElectricMeterEnergyReading reading = ElectricMeterEnergyReading.builder()
                .meter(meter)
                .totalActiveEnergyImportTariff1(request.getTotalActiveEnergyImportTariff1())
                .totalActiveEnergyImportTariff2(request.getTotalActiveEnergyImportTariff2())
                .totalActiveEnergyExportTariff1(request.getTotalActiveEnergyExportTariff1())
                .totalActiveEnergyExportTariff2(request.getTotalActiveEnergyExportTariff2())
                .totalReactiveEnergyImportTariff1(request.getTotalReactiveEnergyImportTariff1())
                .totalReactiveEnergyImportTariff2(request.getTotalReactiveEnergyImportTariff2())
                .totalReactiveEnergyExportTariff1(request.getTotalReactiveEnergyExportTariff1())
                .totalReactiveEnergyExportTariff2(request.getTotalReactiveEnergyExportTariff2())
                .totalApparentEnergyTariff1(request.getTotalApparentEnergyTariff1())
                .totalApparentEnergyTariff2(request.getTotalApparentEnergyTariff2())
                .createdOn(createdOn)
                .build();

        ElectricMeterEnergyReading saved = readingRepository.save(reading);
        usageService.refresh(saved);
        usageService.refreshNext(saved);
        return toResponse(saved);
    }

    /** Creates a reading entered manually from the dashboard (single kWh value). */
    public ElectricMeterEnergyReadingResponse createForMeter(
            Integer companyId,
            Integer meterId,
            CreateMeterReadingRequest request
    ) {
        ElectricMeter meter = meterRepository.findByIdAndCompany_Id(meterId, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Meter not found"));

        if (request.getValue() == null || !Double.isFinite(request.getValue()) || request.getValue() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Reading value must be greater than zero");
        }

        double kwh = toKwh(request.getValue(), request.getUnit());
        // Counters are stored in watts, the same unit the edge devices push, so
        // scale the manual kWh entry to match. (The dashboard divides by 1000
        // again for display, so a manual "100 kWh" reads back as 100 kWh.)
        double stored = kwh * STORED_UNITS_PER_KWH;
        Instant createdOn = request.getCreatedOn() != null ? request.getCreatedOn() : Instant.now();

        touchDevice(meter);

        var existing = readingRepository.findByMeter_IdAndCreatedOn(meter.getId(), createdOn);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        // Manual entries are "usage since the last reading", so add them to the
        // latest cumulative total instead of replacing it.
        ElectricMeterEnergyReading latest = readingRepository
                .findFirstByMeter_IdOrderByCreatedOnDesc(meter.getId())
                .orElse(null);

        // A first manual entry has no baseline; seed zero so its usage is not lost.
        if (latest == null) {
            ElectricMeterEnergyReading baseline = ElectricMeterEnergyReading.builder()
                    .meter(meter)
                    .totalActiveEnergyImportTariff1(0)
                    .totalActiveEnergyImportTariff2(0)
                    .totalActiveEnergyExportTariff1(0)
                    .totalActiveEnergyExportTariff2(0)
                    .totalReactiveEnergyImportTariff1(0)
                    .totalReactiveEnergyImportTariff2(0)
                    .totalReactiveEnergyExportTariff1(0)
                    .totalReactiveEnergyExportTariff2(0)
                    .totalApparentEnergyTariff1(0)
                    .totalApparentEnergyTariff2(0)
                    .createdOn(createdOn.minusSeconds(1))
                    .build();
            ElectricMeterEnergyReading savedBaseline = readingRepository.save(baseline);
            usageService.refresh(savedBaseline);
        }

        double base = latest != null
                ? latest.getTotalActiveEnergyImportTariff1() + latest.getTotalActiveEnergyImportTariff2()
                : 0.0;
        double newTotal = base + stored;

        ElectricMeterEnergyReading reading = ElectricMeterEnergyReading.builder()
                .meter(meter)
                .totalActiveEnergyImportTariff1(newTotal)
                .totalActiveEnergyImportTariff2(0)
                .totalActiveEnergyExportTariff1(0)
                .totalActiveEnergyExportTariff2(0)
                .totalReactiveEnergyImportTariff1(0)
                .totalReactiveEnergyImportTariff2(0)
                .totalReactiveEnergyExportTariff1(0)
                .totalReactiveEnergyExportTariff2(0)
                .totalApparentEnergyTariff1(0)
                .totalApparentEnergyTariff2(0)
                .createdOn(createdOn)
                .build();

        ElectricMeterEnergyReading saved = readingRepository.save(reading);
        usageService.refresh(saved);
        usageService.refreshNext(saved);
        return toResponse(saved);
    }

    /** Edits one stored reading. Null fields keep their stored value. */
    public ElectricMeterEnergyReadingResponse updateReading(
            Integer companyId,
            Integer meterId,
            Long readingId,
            UpdateElectricMeterEnergyReadingRequest request
    ) {
        ElectricMeter meter = meterRepository.findByIdAndCompany_Id(meterId, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Meter not found"));
        ElectricMeterEnergyReading reading = readingRepository.findByIdAndMeter_Id(readingId, meter.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reading not found"));

        if (request.getTotalActiveEnergyImportTariff1() != null)
            reading.setTotalActiveEnergyImportTariff1(request.getTotalActiveEnergyImportTariff1());
        if (request.getTotalActiveEnergyImportTariff2() != null)
            reading.setTotalActiveEnergyImportTariff2(request.getTotalActiveEnergyImportTariff2());
        if (request.getTotalActiveEnergyExportTariff1() != null)
            reading.setTotalActiveEnergyExportTariff1(request.getTotalActiveEnergyExportTariff1());
        if (request.getTotalActiveEnergyExportTariff2() != null)
            reading.setTotalActiveEnergyExportTariff2(request.getTotalActiveEnergyExportTariff2());
        if (request.getTotalReactiveEnergyImportTariff1() != null)
            reading.setTotalReactiveEnergyImportTariff1(request.getTotalReactiveEnergyImportTariff1());
        if (request.getTotalReactiveEnergyImportTariff2() != null)
            reading.setTotalReactiveEnergyImportTariff2(request.getTotalReactiveEnergyImportTariff2());
        if (request.getTotalReactiveEnergyExportTariff1() != null)
            reading.setTotalReactiveEnergyExportTariff1(request.getTotalReactiveEnergyExportTariff1());
        if (request.getTotalReactiveEnergyExportTariff2() != null)
            reading.setTotalReactiveEnergyExportTariff2(request.getTotalReactiveEnergyExportTariff2());
        if (request.getTotalApparentEnergyTariff1() != null)
            reading.setTotalApparentEnergyTariff1(request.getTotalApparentEnergyTariff1());
        if (request.getTotalApparentEnergyTariff2() != null)
            reading.setTotalApparentEnergyTariff2(request.getTotalApparentEnergyTariff2());
        if (request.getCreatedOn() != null) reading.setCreatedOn(request.getCreatedOn());

        // The usage values come from the client and must match the actual
        // difference to the previous reading (first reading: 0).
        usageService.validateUpdate(reading, request);

        boolean timestampChanged = request.getCreatedOn() != null;

        ElectricMeterEnergyReading saved = readingRepository.save(reading);
        if (timestampChanged) {
            usageService.refreshAll(meter.getId());
        } else {
            usageService.refresh(saved);
            usageService.refreshNext(saved);
        }
        return toResponse(saved);
    }

    /** Removes one stored reading. */
    public void deleteReading(Integer companyId, Integer meterId, Long readingId) {
        ElectricMeter meter = meterRepository.findByIdAndCompany_Id(meterId, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Meter not found"));
        ElectricMeterEnergyReading reading = readingRepository.findByIdAndMeter_Id(readingId, meter.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reading not found"));

        // Deleting a reading changes the usage of the reading that followed it.
        ElectricMeterEnergyReading next = readingRepository
                .findFirstByMeter_IdAndCreatedOnGreaterThanOrderByCreatedOnAsc(
                        meter.getId(), reading.getCreatedOn())
                .orElse(null);

        usageService.deleteFor(reading);
        readingRepository.delete(reading);
        readingRepository.flush();

        if (next != null) {
            usageService.refresh(next);
        }
    }

    private double toKwh(double value, String unit) {
        if (unit == null) return value;
        return switch (unit.trim().toLowerCase()) {
            case "mwh" -> value * 1000.0;
            case "wh" -> value / 1000.0;
            default -> value;
        };
    }

    /** Marks the device that owns this meter as seen just now. */
    private void touchDevice(ElectricMeter meter) {
        deviceRepository.findByCompany_IdAndCode(meter.getCompany().getId(), meter.getEdgeId())
                .ifPresent(device -> {
                    device.setLastSeen(Instant.now());
                    device.setStatus("online");
                    deviceRepository.save(device);
                });
    }

    public List<ElectricMeterEnergyReadingResponse> getHistory(Integer meterId, Instant since, int limit) {
        if (!meterRepository.existsById(meterId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Meter not found");
        }

        Instant from = since != null ? since : Instant.EPOCH;
        List<ElectricMeterEnergyReading> readings = readingRepository
                .findByMeter_IdAndCreatedOnGreaterThanEqualOrderByIdAsc(meterId, from, PageRequest.of(0, limit));

        var usageByReading = usageService.ensureFor(readings);

        return readings.stream()
                .map(reading -> toResponse(reading, usageByReading.get(reading.getId())))
                .toList();
    }

    /** Paginated history, newest-first by default, with an optional period. */
    public PagedResponse<ElectricMeterEnergyReadingResponse> getHistoryPage(
            Integer meterId,
            Instant from,
            Instant to,
            int page,
            int size,
            String order
    ) {
        if (!meterRepository.existsById(meterId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Meter not found");
        }

        Sort.Direction direction;
        if ("asc".equalsIgnoreCase(order)) {
            direction = Sort.Direction.ASC;
        } else if ("desc".equalsIgnoreCase(order)) {
            direction = Sort.Direction.DESC;
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "order must be asc or desc");
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(direction, "createdOn").and(Sort.by(direction, "id"))
        );
        Instant fromInstant = from != null ? from : Instant.EPOCH;
        Instant toInstant = to != null ? to : Instant.now().plus(1, ChronoUnit.DAYS);

        Page<ElectricMeterEnergyReading> result =
                readingRepository.findPageByMeterAndCreatedOnBetween(
                        meterId, fromInstant, toInstant, pageable);

        Map<Long, ElectricMeterEnergyUsageData> usageByReading =
                usageService.ensureFor(result.getContent());
        List<ElectricMeterEnergyReadingResponse> content = result.getContent().stream()
                .map(reading -> toResponse(reading, usageByReading.get(reading.getId())))
                .toList();

        return PagedResponse.<ElectricMeterEnergyReadingResponse>builder()
                .content(content)
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .first(result.isFirst())
                .last(result.isLast())
                .build();
    }

    private ElectricMeterEnergyReadingResponse toResponse(ElectricMeterEnergyReading reading) {
        return toResponse(reading, usageService.getOrCompute(reading));
    }

    private ElectricMeterEnergyReadingResponse toResponse(
            ElectricMeterEnergyReading reading,
            ElectricMeterEnergyUsageData usage
    ) {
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
                .usage(usageService.toResponse(usage))
                .build();
    }
}
