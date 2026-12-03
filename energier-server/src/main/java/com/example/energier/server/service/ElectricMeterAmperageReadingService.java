package com.example.energier.server.service;

import com.example.energier.server.model.request.CreateElectricMeterAmperageReadingRequest;
import com.example.energier.server.model.responce.ElectricMeterAmperageReadingResponse;
import com.example.energier.server.model.responce.PagedResponse;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterAmperageReading;
import com.example.energier.server.repository.DeviceRepository;
import com.example.energier.server.repository.ElectricMeterAmperageReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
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
 * Electric-meter phase amperage samples.
 *
 * <p>The edge device posts raw phase currents. They are stored and returned
 * exactly as received: no scaling, coefficient, rounding or other calculation
 * is applied.</p>
 */
@Service
@Transactional
@RequiredArgsConstructor
public class ElectricMeterAmperageReadingService {

    private static final String UNIT = "A";

    private final ElectricMeterAmperageReadingRepository amperageRepository;
    private final ElectricMeterRepository meterRepository;
    private final DeviceRepository deviceRepository;

    /** Saves one edge sample. A repeat for the same meter and timestamp is idempotent. */
    public ElectricMeterAmperageReadingResponse create(CreateElectricMeterAmperageReadingRequest request) {
        ElectricMeter meter = meterRepository
                .findByEdgeIdAndEdgeMeterId(request.getEdgeId(), request.getEdgeMeterId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No meter registered for edgeId=" + request.getEdgeId()
                                + ", edgeMeterId=" + request.getEdgeMeterId()));

        double l1 = requireAmperage(request.getAmperageL1(), "amperageL1");
        double l2 = requireAmperage(request.getAmperageL2(), "amperageL2");
        double l3 = requireAmperage(request.getAmperageL3(), "amperageL3");
        Instant createdOn = request.getCreatedOn() != null ? request.getCreatedOn() : Instant.now();

        // The edge may retry after a timeout; the unique (meter, createdOn)
        // pair makes the retry a no-op instead of a duplicate.
        var existing = amperageRepository.findByMeter_IdAndCreatedOn(meter.getId(), createdOn);
        if (existing.isPresent()) {
            return toResponse(existing.get());
        }

        ElectricMeterAmperageReading saved;
        try {
            saved = amperageRepository.saveAndFlush(
                    ElectricMeterAmperageReading.builder()
                            .meter(meter)
                            .amperageL1(l1)
                            .amperageL2(l2)
                            .amperageL3(l3)
                            .createdOn(createdOn)
                            .build());
        } catch (DataIntegrityViolationException exception) {
            // Two edge requests can race past the lookup above; the unique
            // (meter, createdOn) constraint is the final guard.
            return amperageRepository.findByMeter_IdAndCreatedOn(meter.getId(), createdOn)
                    .map(this::toResponse)
                    .orElseThrow(() -> exception);
        }

        touchDevice(meter);
        return toResponse(saved);
    }

    /** Unpaginated amperage history for simple charts/tables. */
    @Transactional(readOnly = true)
    public List<ElectricMeterAmperageReadingResponse> getHistory(
            Integer meterId,
            Instant from,
            Instant to,
            int limit,
            String order
    ) {
        Pageable pageable = PageRequest.of(0, limit, sortFor(order));
        return amperageRepository
                .findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThan(
                        meterId, fromOrDefault(from), toOrDefault(to), pageable)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    /** Paginated amperage history with report/statistics metadata. */
    @Transactional(readOnly = true)
    public PagedResponse<ElectricMeterAmperageReadingResponse> getPage(
            Integer meterId,
            Instant from,
            Instant to,
            int page,
            int size,
            String order
    ) {
        Pageable pageable = PageRequest.of(page, size, sortFor(order));
        Page<ElectricMeterAmperageReading> result =
                amperageRepository.findPageByMeterAndCreatedOnBetween(
                        meterId, fromOrDefault(from), toOrDefault(to), pageable);

        return PagedResponse.<ElectricMeterAmperageReadingResponse>builder()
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
    private double requireAmperage(Double value, String field) {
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

    private ElectricMeterAmperageReadingResponse toResponse(ElectricMeterAmperageReading reading) {
        return ElectricMeterAmperageReadingResponse.builder()
                .id(reading.getId())
                .meterId(reading.getMeter().getId())
                .amperageL1(reading.getAmperageL1())
                .amperageL2(reading.getAmperageL2())
                .amperageL3(reading.getAmperageL3())
                .unit(UNIT)
                .createdOn(reading.getCreatedOn())
                .build();
    }
}
