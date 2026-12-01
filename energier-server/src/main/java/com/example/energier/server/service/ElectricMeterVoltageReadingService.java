package com.example.energier.server.service;

import com.example.energier.server.model.request.CreateElectricMeterVoltageReadingRequest;
import com.example.energier.server.model.responce.ElectricMeterVoltageReadingResponse;
import com.example.energier.server.model.responce.PagedResponse;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterVoltageReading;
import com.example.energier.server.repository.DeviceRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.repository.ElectricMeterVoltageReadingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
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

/**
 * Electric-meter voltage samples.
 *
 * <p>The edge device posts raw phase voltages. They are stored and returned
 * exactly as received: no scaling, coefficient, rounding or other calculation
 * is applied.</p>
 */
@Service
@Transactional
@RequiredArgsConstructor
public class ElectricMeterVoltageReadingService {

    private static final String UNIT = "V";

    private final ElectricMeterVoltageReadingRepository voltageRepository;
    private final ElectricMeterRepository meterRepository;
    private final DeviceRepository deviceRepository;

    /** Saves one edge sample. A repeat for the same meter and timestamp is idempotent. */
    public ElectricMeterVoltageReadingResponse create(CreateElectricMeterVoltageReadingRequest request) {
        ElectricMeter meter = meterRepository
                .findByEdgeIdAndEdgeMeterId(request.getEdgeId(), request.getEdgeMeterId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No meter registered for edgeId=" + request.getEdgeId()
                                + ", edgeMeterId=" + request.getEdgeMeterId()));

        double l1 = requireVoltage(request.getVoltageL1(), "voltageL1");
        double l2 = requireVoltage(request.getVoltageL2(), "voltageL2");
        double l3 = requireVoltage(request.getVoltageL3(), "voltageL3");
        Instant createdOn = request.getCreatedOn() != null ? request.getCreatedOn() : Instant.now();

        // The edge may retry after a timeout; the unique (meter, createdOn)
        // pair makes the retry a no-op instead of a duplicate.
        var existing = voltageRepository.findByMeter_IdAndCreatedOn(meter.getId(), createdOn);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        ElectricMeterVoltageReading saved;
        try {
            saved = voltageRepository.saveAndFlush(
                    ElectricMeterVoltageReading.builder()
                            .meter(meter)
                            .voltageL1(l1)
                            .voltageL2(l2)
                            .voltageL3(l3)
                            .createdOn(createdOn)
                            .build());
        } catch (DataIntegrityViolationException exception) {
            // Two edge requests can race past the lookup above; the unique
            // (meter, createdOn) constraint is the final guard.
            return voltageRepository.findByMeter_IdAndCreatedOn(meter.getId(), createdOn)
                    .map(this::toResponse)
                    .orElseThrow(() -> exception);
        }

        touchDevice(meter);
        return toResponse(saved);
    }

    /** Unpaginated voltage history for simple charts/tables. */
    @Transactional(readOnly = true)
    public List<ElectricMeterVoltageReadingResponse> getHistory(
            Integer meterId,
            Instant from,
            Instant to,
            int limit,
            String order
    ) {
        Pageable pageable = PageRequest.of(0, limit, sortFor(order));
        return voltageRepository
                .findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThan(
                        meterId, fromOrDefault(from), toOrDefault(to), pageable)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /** Paginated voltage history with report/statistics metadata. */
    @Transactional(readOnly = true)
    public PagedResponse<ElectricMeterVoltageReadingResponse> getPage(
            Integer meterId,
            Instant from,
            Instant to,
            int page,
            int size,
            String order
    ) {
        Pageable pageable = PageRequest.of(page, size, sortFor(order));
        Page<ElectricMeterVoltageReading> result =
                voltageRepository.findPageByMeterAndCreatedOnBetween(
                        meterId, fromOrDefault(from), toOrDefault(to), pageable);

        return PagedResponse.<ElectricMeterVoltageReadingResponse>builder()
                .content(result.getContent().stream().map(this::toResponse).toList())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .first(result.isFirst())
                .last(result.isLast())
                .build();
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private Sort sortFor(String order) {
        Sort.Direction direction;
        if ("asc".equalsIgnoreCase(order)) {
            direction = Sort.Direction.ASC;
        } else if ("desc".equalsIgnoreCase(order)) {
            direction = Sort.Direction.DESC;
        } else {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "order must be asc or desc");
        }
        return Sort.by(direction, "createdOn").and(Sort.by(direction, "id"));
    }

    private Instant fromOrDefault(Instant from) {
        return from != null ? from : Instant.EPOCH;
    }

    private Instant toOrDefault(Instant to) {
        return to != null ? to : Instant.now().plus(1, ChronoUnit.DAYS);
    }

    /** Values are accepted as-is; only null/non-finite input is rejected. */
    private double requireVoltage(Double value, String field) {
        if (value == null || !Double.isFinite(value)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, field + " is required and must be a finite number");
        }
        return value;
    }

    private void touchDevice(ElectricMeter meter) {
        deviceRepository.findByCompany_IdAndCode(meter.getCompany().getId(), meter.getEdgeId())
                .ifPresent(device -> {
                    device.setLastSeen(Instant.now());
                    device.setStatus("online");
                    deviceRepository.save(device);
                });
    }

    private ElectricMeterVoltageReadingResponse toResponse(ElectricMeterVoltageReading reading) {
        return ElectricMeterVoltageReadingResponse.builder()
                .id(reading.getId())
                .meterId(reading.getMeter().getId())
                .voltageL1(reading.getVoltageL1())
                .voltageL2(reading.getVoltageL2())
                .voltageL3(reading.getVoltageL3())
                .unit(UNIT)
                .createdOn(reading.getCreatedOn())
                .build();
    }
}
