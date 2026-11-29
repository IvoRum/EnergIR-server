package com.example.energier.server.service;

import com.example.energier.server.model.request.ElectricMeterEnergyUsageRequest;
import com.example.energier.server.model.request.UpdateElectricMeterEnergyReadingRequest;
import com.example.energier.server.model.responce.ElectricMeterEnergyUsageResponse;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.persistence.ElectricMeterEnergyUsageData;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterEnergyUsageDataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Calculates and stores how much energy an electric meter used between two
 * consecutive readings. The raw reading is a cumulative counter; this service
 * keeps the per-interval usage that the UI charts.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class ElectricMeterEnergyUsageService {

    /** Tolerated floating-point difference between a submitted and computed usage. */
    private static final double TOLERANCE = 0.001;

    private final ElectricMeterEnergyUsageDataRepository usageRepository;
    private final ElectricMeterEnergyReadingRepository readingRepository;

    /**
     * Stored usage for one reading, computed and persisted on first access.
     * Legacy readings created before the usage table existed are backfilled
     * the first time they are returned.
     */
    public ElectricMeterEnergyUsageData getOrCompute(ElectricMeterEnergyReading reading) {
        return usageRepository.findByReading_Id(reading.getId())
                .orElseGet(() -> computeAndStore(reading));
    }

    /**
     * Ensures every reading in the list has a usage row and returns them keyed
     * by reading id. Used by history/report endpoints to avoid N+1 lookups.
     */
    public Map<Long, ElectricMeterEnergyUsageData> ensureFor(List<ElectricMeterEnergyReading> readings) {
        if (readings.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = readings.stream().map(ElectricMeterEnergyReading::getId).toList();
        Map<Long, ElectricMeterEnergyUsageData> byReading = usageRepository.findByReading_IdIn(ids).stream()
                .collect(Collectors.toMap(usage -> usage.getReading().getId(), Function.identity()));
        for (ElectricMeterEnergyReading reading : readings) {
            if (!byReading.containsKey(reading.getId())) {
                byReading.put(reading.getId(), computeAndStore(reading));
            }
        }
        return byReading;
    }

    /** Recomputes and stores the usage of one reading from its previous reading. */
    public ElectricMeterEnergyUsageData refresh(ElectricMeterEnergyReading reading) {
        ElectricMeterEnergyReading previous = previousFor(reading.getMeter().getId(), reading.getCreatedOn());
        ElectricMeterEnergyUsageData usage = usageRepository.findByReading_Id(reading.getId())
                .orElseGet(() -> newUsage(reading));
        fill(usage, previous, reading);
        return usageRepository.save(usage);
    }

    /** A changed reading also changes the usage of the reading that follows it. */
    public void refreshNext(ElectricMeterEnergyReading reading) {
        readingRepository
                .findFirstByMeter_IdAndCreatedOnGreaterThanOrderByCreatedOnAsc(
                        reading.getMeter().getId(), reading.getCreatedOn())
                .ifPresent(this::refresh);
    }

    /**
     * Recomputes every usage row of a meter. Needed when a reading's timestamp
     * changes, because the reading may move to a different place in the
     * sequence and affect both its old and new neighbours.
     */
    public void refreshAll(Integer meterId) {
        Map<Long, ElectricMeterEnergyUsageData> byReading =
                usageRepository.findByMeter_IdOrderByCreatedOnAsc(meterId).stream()
                        .collect(Collectors.toMap(usage -> usage.getReading().getId(), Function.identity()));

        ElectricMeterEnergyReading previous = null;
        for (ElectricMeterEnergyReading reading : readingRepository.findByMeter_IdOrderByCreatedOnAsc(meterId)) {
            ElectricMeterEnergyUsageData usage = byReading.get(reading.getId());
            if (usage == null) {
                usage = newUsage(reading);
            }
            fill(usage, previous, reading);
            usageRepository.save(usage);
            previous = reading;
        }
    }

    public void deleteFor(ElectricMeterEnergyReading reading) {
        usageRepository.deleteAllByReading_Id(reading.getId());
    }

    public void deleteForMeter(Integer meterId) {
        usageRepository.deleteAllByMeter_Id(meterId);
    }

    /**
     * Validates the usage values submitted with a reading correction.
     *
     * <p>For every counter the caller edits, both the reading and the usage
     * must be present, and the usage must equal
     * {@code max(0, currentReading - previousReading)} multiplied by the
     * meter's coefficient when one is set. The candidate reading must already
     * carry the submitted counter values and timestamp.</p>
     */
    public void validateUpdate(
            ElectricMeterEnergyReading candidate,
            UpdateElectricMeterEnergyReadingRequest request
    ) {
        ElectricMeterEnergyUsageRequest usage = request.getUsage();
        ElectricMeterEnergyReading previous = previousFor(
                candidate.getMeter().getId(), candidate.getCreatedOn());

        boolean anyCounter = false;

        if (request.getTotalActiveEnergyImportTariff1() != null) {
            anyCounter = true;
            validateField("totalActiveEnergyImportTariff1",
                    candidate.getTotalActiveEnergyImportTariff1(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalActiveEnergyImportTariff1),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalActiveEnergyImportTariff1), candidate.getMeter());
        }
        if (request.getTotalActiveEnergyImportTariff2() != null) {
            anyCounter = true;
            validateField("totalActiveEnergyImportTariff2",
                    candidate.getTotalActiveEnergyImportTariff2(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalActiveEnergyImportTariff2),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalActiveEnergyImportTariff2), candidate.getMeter());
        }
        if (request.getTotalActiveEnergyExportTariff1() != null) {
            anyCounter = true;
            validateField("totalActiveEnergyExportTariff1",
                    candidate.getTotalActiveEnergyExportTariff1(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalActiveEnergyExportTariff1),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalActiveEnergyExportTariff1), candidate.getMeter());
        }
        if (request.getTotalActiveEnergyExportTariff2() != null) {
            anyCounter = true;
            validateField("totalActiveEnergyExportTariff2",
                    candidate.getTotalActiveEnergyExportTariff2(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalActiveEnergyExportTariff2),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalActiveEnergyExportTariff2), candidate.getMeter());
        }
        if (request.getTotalReactiveEnergyImportTariff1() != null) {
            anyCounter = true;
            validateField("totalReactiveEnergyImportTariff1",
                    candidate.getTotalReactiveEnergyImportTariff1(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalReactiveEnergyImportTariff1),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalReactiveEnergyImportTariff1), candidate.getMeter());
        }
        if (request.getTotalReactiveEnergyImportTariff2() != null) {
            anyCounter = true;
            validateField("totalReactiveEnergyImportTariff2",
                    candidate.getTotalReactiveEnergyImportTariff2(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalReactiveEnergyImportTariff2),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalReactiveEnergyImportTariff2), candidate.getMeter());
        }
        if (request.getTotalReactiveEnergyExportTariff1() != null) {
            anyCounter = true;
            validateField("totalReactiveEnergyExportTariff1",
                    candidate.getTotalReactiveEnergyExportTariff1(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalReactiveEnergyExportTariff1),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalReactiveEnergyExportTariff1), candidate.getMeter());
        }
        if (request.getTotalReactiveEnergyExportTariff2() != null) {
            anyCounter = true;
            validateField("totalReactiveEnergyExportTariff2",
                    candidate.getTotalReactiveEnergyExportTariff2(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalReactiveEnergyExportTariff2),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalReactiveEnergyExportTariff2), candidate.getMeter());
        }
        if (request.getTotalApparentEnergyTariff1() != null) {
            anyCounter = true;
            validateField("totalApparentEnergyTariff1",
                    candidate.getTotalApparentEnergyTariff1(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalApparentEnergyTariff1),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalApparentEnergyTariff1), candidate.getMeter());
        }
        if (request.getTotalApparentEnergyTariff2() != null) {
            anyCounter = true;
            validateField("totalApparentEnergyTariff2",
                    candidate.getTotalApparentEnergyTariff2(), previousValue(previous,
                            ElectricMeterEnergyReading::getTotalApparentEnergyTariff2),
                    usageValue(usage, ElectricMeterEnergyUsageRequest::getTotalApparentEnergyTariff2), candidate.getMeter());
        }

        // A usage value without its reading value is not a complete edit.
        if (usage != null) {
            rejectUsageWithoutCounter("totalActiveEnergyImportTariff1",
                    request.getTotalActiveEnergyImportTariff1(), usage.getTotalActiveEnergyImportTariff1());
            rejectUsageWithoutCounter("totalActiveEnergyImportTariff2",
                    request.getTotalActiveEnergyImportTariff2(), usage.getTotalActiveEnergyImportTariff2());
            rejectUsageWithoutCounter("totalActiveEnergyExportTariff1",
                    request.getTotalActiveEnergyExportTariff1(), usage.getTotalActiveEnergyExportTariff1());
            rejectUsageWithoutCounter("totalActiveEnergyExportTariff2",
                    request.getTotalActiveEnergyExportTariff2(), usage.getTotalActiveEnergyExportTariff2());
            rejectUsageWithoutCounter("totalReactiveEnergyImportTariff1",
                    request.getTotalReactiveEnergyImportTariff1(), usage.getTotalReactiveEnergyImportTariff1());
            rejectUsageWithoutCounter("totalReactiveEnergyImportTariff2",
                    request.getTotalReactiveEnergyImportTariff2(), usage.getTotalReactiveEnergyImportTariff2());
            rejectUsageWithoutCounter("totalReactiveEnergyExportTariff1",
                    request.getTotalReactiveEnergyExportTariff1(), usage.getTotalReactiveEnergyExportTariff1());
            rejectUsageWithoutCounter("totalReactiveEnergyExportTariff2",
                    request.getTotalReactiveEnergyExportTariff2(), usage.getTotalReactiveEnergyExportTariff2());
            rejectUsageWithoutCounter("totalApparentEnergyTariff1",
                    request.getTotalApparentEnergyTariff1(), usage.getTotalApparentEnergyTariff1());
            rejectUsageWithoutCounter("totalApparentEnergyTariff2",
                    request.getTotalApparentEnergyTariff2(), usage.getTotalApparentEnergyTariff2());
        }

        if (anyCounter && usage == null) {
            throw badRequest("Editing a reading requires usage values; send `usage` next to the edited counters");
        }
    }

    public ElectricMeterEnergyUsageResponse toResponse(ElectricMeterEnergyUsageData usage) {
        ElectricMeter meter = usage.getMeter();
        return ElectricMeterEnergyUsageResponse.builder()
                .totalActiveEnergyImportTariff1(applyCoefficient(meter, usage.getTotalActiveEnergyImportTariff1()))
                .totalActiveEnergyImportTariff2(applyCoefficient(meter, usage.getTotalActiveEnergyImportTariff2()))
                .totalActiveEnergyExportTariff1(applyCoefficient(meter, usage.getTotalActiveEnergyExportTariff1()))
                .totalActiveEnergyExportTariff2(applyCoefficient(meter, usage.getTotalActiveEnergyExportTariff2()))
                .totalReactiveEnergyImportTariff1(applyCoefficient(meter, usage.getTotalReactiveEnergyImportTariff1()))
                .totalReactiveEnergyImportTariff2(applyCoefficient(meter, usage.getTotalReactiveEnergyImportTariff2()))
                .totalReactiveEnergyExportTariff1(applyCoefficient(meter, usage.getTotalReactiveEnergyExportTariff1()))
                .totalReactiveEnergyExportTariff2(applyCoefficient(meter, usage.getTotalReactiveEnergyExportTariff2()))
                .totalApparentEnergyTariff1(applyCoefficient(meter, usage.getTotalApparentEnergyTariff1()))
                .totalApparentEnergyTariff2(applyCoefficient(meter, usage.getTotalApparentEnergyTariff2()))
                .build();
    }

    /** Usage is returned multiplied by the meter's coefficient; no coefficient means unchanged. */
    private double applyCoefficient(ElectricMeter meter, double value) {
        return meter == null ? value : meter.applyCoefficient(value);
    }

    private void validateField(
            String field,
            double current,
            Double previous,
            Double submittedUsage,
            ElectricMeter meter
    ) {
        if (submittedUsage == null) {
            throw badRequest("Missing usage for " + field + "; send both the reading and its usage");
        }
        if (submittedUsage < 0) {
            throw badRequest("Usage for " + field + " cannot be negative");
        }
        // The first reading has no baseline, so its usage is always 0.
        double rawExpected = previous == null ? 0.0 : Math.max(0.0, current - previous);
        double expected = meter.applyCoefficient(rawExpected);
        if (Math.abs(submittedUsage - expected) > TOLERANCE) {
            String baseline = previous == null ? "no previous reading" : previous + " W";
            throw badRequest("Invalid usage for " + field + ": expected " + expected
                    + " W (current " + current + " W, previous " + baseline + "), got "
                    + submittedUsage + " W");
        }
    }

    private void rejectUsageWithoutCounter(String field, Double counter, Double usage) {
        if (counter == null && usage != null) {
            throw badRequest("Usage for " + field + " requires its reading value too");
        }
    }

    private Double usageValue(
            ElectricMeterEnergyUsageRequest usage,
            Function<ElectricMeterEnergyUsageRequest, Double> getter
    ) {
        return usage == null ? null : getter.apply(usage);
    }

    private Double previousValue(
            ElectricMeterEnergyReading previous,
            Function<ElectricMeterEnergyReading, Double> getter
    ) {
        return previous == null ? null : getter.apply(previous);
    }

    private ElectricMeterEnergyReading previousFor(Integer meterId, Instant createdOn) {
        return readingRepository
                .findFirstByMeter_IdAndCreatedOnLessThanOrderByCreatedOnDesc(meterId, createdOn)
                .orElse(null);
    }

    private ElectricMeterEnergyUsageData computeAndStore(ElectricMeterEnergyReading reading) {
        ElectricMeterEnergyReading previous = previousFor(
                reading.getMeter().getId(), reading.getCreatedOn());
        ElectricMeterEnergyUsageData usage = usageRepository.findByReading_Id(reading.getId())
                .orElseGet(() -> newUsage(reading));
        fill(usage, previous, reading);
        return usageRepository.save(usage);
    }

    private ElectricMeterEnergyUsageData newUsage(ElectricMeterEnergyReading reading) {
        return ElectricMeterEnergyUsageData.builder()
                .reading(reading)
                .meter(reading.getMeter())
                .createdOn(reading.getCreatedOn())
                .build();
    }

    private void fill(
            ElectricMeterEnergyUsageData usage,
            ElectricMeterEnergyReading previous,
            ElectricMeterEnergyReading current
    ) {
        usage.setCreatedOn(current.getCreatedOn());
        usage.setTotalActiveEnergyImportTariff1(
                delta(previous == null ? null : previous.getTotalActiveEnergyImportTariff1(),
                        current.getTotalActiveEnergyImportTariff1()));
        usage.setTotalActiveEnergyImportTariff2(
                delta(previous == null ? null : previous.getTotalActiveEnergyImportTariff2(),
                        current.getTotalActiveEnergyImportTariff2()));
        usage.setTotalActiveEnergyExportTariff1(
                delta(previous == null ? null : previous.getTotalActiveEnergyExportTariff1(),
                        current.getTotalActiveEnergyExportTariff1()));
        usage.setTotalActiveEnergyExportTariff2(
                delta(previous == null ? null : previous.getTotalActiveEnergyExportTariff2(),
                        current.getTotalActiveEnergyExportTariff2()));
        usage.setTotalReactiveEnergyImportTariff1(
                delta(previous == null ? null : previous.getTotalReactiveEnergyImportTariff1(),
                        current.getTotalReactiveEnergyImportTariff1()));
        usage.setTotalReactiveEnergyImportTariff2(
                delta(previous == null ? null : previous.getTotalReactiveEnergyImportTariff2(),
                        current.getTotalReactiveEnergyImportTariff2()));
        usage.setTotalReactiveEnergyExportTariff1(
                delta(previous == null ? null : previous.getTotalReactiveEnergyExportTariff1(),
                        current.getTotalReactiveEnergyExportTariff1()));
        usage.setTotalReactiveEnergyExportTariff2(
                delta(previous == null ? null : previous.getTotalReactiveEnergyExportTariff2(),
                        current.getTotalReactiveEnergyExportTariff2()));
        usage.setTotalApparentEnergyTariff1(
                delta(previous == null ? null : previous.getTotalApparentEnergyTariff1(),
                        current.getTotalApparentEnergyTariff1()));
        usage.setTotalApparentEnergyTariff2(
                delta(previous == null ? null : previous.getTotalApparentEnergyTariff2(),
                        current.getTotalApparentEnergyTariff2()));
    }

    /** A counter reset makes current lower than previous; chart zero, never a negative bar. */
    private double delta(Double previous, double current) {
        if (previous == null) {
            return 0.0;
        }
        return Math.max(0.0, current - previous);
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
