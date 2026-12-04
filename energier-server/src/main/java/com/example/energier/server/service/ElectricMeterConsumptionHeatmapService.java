package com.example.energier.server.service;

import com.example.energier.server.model.responce.ElectricMeterConsumptionHeatmapResponse;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Aggregates every reading in the week, independently of history pagination. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ElectricMeterConsumptionHeatmapService {
    private static final long MAX_INTERVAL_SECONDS = 3600;
    private final ElectricMeterRepository meterRepository;
    private final ElectricMeterEnergyReadingRepository readingRepository;

    public ElectricMeterConsumptionHeatmapResponse getHeatmap(
            Integer companyId, Integer meterId, LocalDate weekStart, String timeZone) {
        ElectricMeter meter = meterRepository.findByIdAndCompany_Id(meterId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meter not found"));
        ZoneId zone;
        try {
            zone = ZoneId.of(timeZone);
        } catch (DateTimeException | NullPointerException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid time zone");
        }
        if (weekStart == null || weekStart.getYear() < 2000 || weekStart.getYear() > 2100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid week start");
        }
        Instant from = weekStart.atStartOfDay(zone).toInstant();
        Instant to = weekStart.plusDays(7).atStartOfDay(zone).toInstant();
        Map<String, Bucket> buckets = new LinkedHashMap<>();
        for (int day = 0; day < 7; day++) {
            for (int hour = 0; hour < 24; hour++) {
                LocalDate date = weekStart.plusDays(day);
                buckets.put(key(date, hour), new Bucket(date, hour));
            }
        }
        // Count actual elapsed hours, including both repeated autumn hours and
        // the missing spring hour. The display always keeps its 7 x 24 shape.
        for (Instant cursor = from; cursor.isBefore(to); cursor = cursor.plus(1, ChronoUnit.HOURS)) {
            ZonedDateTime local = cursor.atZone(zone);
            buckets.get(key(local.toLocalDate(), local.getHour())).durationSeconds += 3600;
        }

        List<ElectricMeterEnergyReading> readings = new ArrayList<>();
        readingRepository.findFirstByMeter_IdAndCreatedOnLessThanOrderByCreatedOnDesc(meterId, from)
                .ifPresent(readings::add);
        readings.addAll(readingRepository
                .findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThanOrderByCreatedOnAsc(meterId, from, to));
        readingRepository.findFirstByMeter_IdAndCreatedOnGreaterThanEqualOrderByCreatedOnAsc(meterId, to)
                .ifPresent(readings::add);

        int excluded = 0;
        for (int index = 1; index < readings.size(); index++) {
            ElectricMeterEnergyReading previous = readings.get(index - 1);
            ElectricMeterEnergyReading current = readings.get(index);
            Instant start = previous.getCreatedOn().isBefore(from) ? from : previous.getCreatedOn();
            Instant end = current.getCreatedOn().isAfter(to) ? to : current.getCreatedOn();
            if (!start.isBefore(end)) continue;
            double seconds = Duration.between(previous.getCreatedOn(), current.getCreatedOn()).toNanos() / 1e9;
            double t1 = current.getTotalActiveEnergyImportTariff1() - previous.getTotalActiveEnergyImportTariff1();
            double t2 = current.getTotalActiveEnergyImportTariff2() - previous.getTotalActiveEnergyImportTariff2();
            if (!Double.isFinite(t1) || !Double.isFinite(t2)) {
                excluded++;
                continue;
            }
            double kwh = meter.applyCoefficient(t1 + t2) / 1000.0;
            // Sparse manual readings cannot describe when during a day energy
            // was used. Never fabricate an hourly pattern from such gaps/resets.
            if (seconds <= 0 || seconds > MAX_INTERVAL_SECONDS || t1 < 0 || t2 < 0 ||
                    !Double.isFinite(kwh) || kwh < 0) {
                excluded++;
                continue;
            }
            Instant cursor = start;
            while (cursor.isBefore(end)) {
                ZonedDateTime local = cursor.atZone(zone);
                Instant nextHour = local.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant();
                Instant segmentEnd = nextHour.isBefore(end) ? nextHour : end;
                double overlap = Duration.between(cursor, segmentEnd).toNanos() / 1e9;
                Bucket bucket = buckets.get(key(local.toLocalDate(), local.getHour()));
                bucket.kwh += kwh * overlap / seconds;
                bucket.coveredSeconds += overlap;
                bucket.estimated |= overlap < seconds;
                cursor = segmentEnd;
            }
        }
        List<ElectricMeterConsumptionHeatmapResponse.Cell> cells = buckets.values().stream()
                .map(bucket -> new ElectricMeterConsumptionHeatmapResponse.Cell(
                        bucket.date, bucket.hour,
                        bucket.coveredSeconds > 0 ? bucket.kwh : null,
                        bucket.durationSeconds > 0 ? Math.min(100, bucket.coveredSeconds / bucket.durationSeconds * 100) : 0,
                        bucket.estimated))
                .toList();
        return new ElectricMeterConsumptionHeatmapResponse(meterId, weekStart, zone.getId(), "kWh", excluded, cells);
    }

    private String key(LocalDate date, int hour) {
        return date + ":" + hour;
    }

    private static class Bucket {
        private final LocalDate date;
        private final int hour;
        private double kwh;
        private double coveredSeconds;
        private double durationSeconds;
        private boolean estimated;

        private Bucket(LocalDate date, int hour) {
            this.date = date;
            this.hour = hour;
        }
    }
}
