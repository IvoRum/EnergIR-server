package com.example.energier.server;

import com.example.energier.server.model.responce.ElectricMeterConsumptionHeatmapResponse;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.service.ElectricMeterConsumptionHeatmapService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ElectricMeterConsumptionHeatmapServiceTests {
    @Mock ElectricMeterRepository meters;
    @Mock ElectricMeterEnergyReadingRepository readings;
    private ElectricMeterConsumptionHeatmapService service;
    private ElectricMeter meter;
    private final LocalDate monday = LocalDate.of(2026, 1, 5);

    @BeforeEach
    void setUp() {
        service = new ElectricMeterConsumptionHeatmapService(meters, readings);
        meter = ElectricMeter.builder().id(7).build();
    }

    private ElectricMeterEnergyReading sample(Instant time, double t1, double t2) {
        return ElectricMeterEnergyReading.builder().meter(meter).createdOn(time)
                .totalActiveEnergyImportTariff1(t1).totalActiveEnergyImportTariff2(t2).build();
    }

    private void givenReadings(LocalDate start, String zone, List<ElectricMeterEnergyReading> source) {
        when(meters.findByIdAndCompany_Id(7, 1)).thenReturn(Optional.of(meter));
        Instant from = start.atStartOfDay(ZoneId.of(zone)).toInstant();
        Instant to = start.plusDays(7).atStartOfDay(ZoneId.of(zone)).toInstant();
        List<ElectricMeterEnergyReading> sorted = source.stream()
                .sorted(Comparator.comparing(ElectricMeterEnergyReading::getCreatedOn)).toList();
        when(readings.findFirstByMeter_IdAndCreatedOnLessThanOrderByCreatedOnDesc(7, from))
                .thenReturn(sorted.stream().filter(row -> row.getCreatedOn().isBefore(from)).reduce((a, b) -> b));
        when(readings.findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThanOrderByCreatedOnAsc(7, from, to))
                .thenReturn(sorted.stream().filter(row -> !row.getCreatedOn().isBefore(from) && row.getCreatedOn().isBefore(to)).toList());
        when(readings.findFirstByMeter_IdAndCreatedOnGreaterThanEqualOrderByCreatedOnAsc(7, to))
                .thenReturn(sorted.stream().filter(row -> !row.getCreatedOn().isBefore(to)).findFirst());
    }

    private ElectricMeterConsumptionHeatmapResponse.Cell cell(
            ElectricMeterConsumptionHeatmapResponse result, LocalDate day, int hour) {
        return result.cells().stream().filter(cell -> cell.date().equals(day) && cell.hour() == hour)
                .findFirst().orElseThrow();
    }

    @Test
    void sumsBothImportTariffsAndConvertsToKwhExactlyOnce() {
        Instant start = monday.atStartOfDay(ZoneOffset.UTC).toInstant();
        givenReadings(monday, "UTC", List.of(sample(start, 100000, 200000),
                sample(start.plus(1, ChronoUnit.HOURS), 101000, 200500)));
        var result = service.getHeatmap(1, 7, monday, "UTC");
        assertEquals(168, result.cells().size());
        assertEquals("kWh", result.unit());
        assertEquals(1.5, cell(result, monday, 0).kwh(), 0.000001);
        assertEquals(100, cell(result, monday, 0).coveragePercent(), 0.000001);
        assertNull(cell(result, monday, 1).kwh());
        assertEquals(0, result.excludedIntervals());
    }

    @Test
    void usesAllSamplesNotTheLastThirtyAndAppliesMeterCoefficient() {
        meter.setCoefficient(2.0);
        Instant start = monday.atStartOfDay(ZoneOffset.UTC).toInstant();
        List<ElectricMeterEnergyReading> samples = new ArrayList<>();
        for (int minute = 0; minute <= 120; minute++) {
            samples.add(sample(start.plus(minute, ChronoUnit.MINUTES), minute * 1000, 0));
        }
        givenReadings(monday, "UTC", samples);
        var result = service.getHeatmap(1, 7, monday, "UTC");
        assertEquals(120, cell(result, monday, 0).kwh(), 0.000001);
        assertEquals(120, cell(result, monday, 1).kwh(), 0.000001);
        assertNull(cell(result, monday, 2).kwh());
    }

    @Test
    void clipsIntervalsAtBothWeekBoundariesAndReportsPartialCoverage() {
        Instant start = monday.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = start.plus(7, ChronoUnit.DAYS);
        givenReadings(monday, "UTC", List.of(
                sample(start.minus(30, ChronoUnit.MINUTES), 0, 0),
                sample(start.plus(30, ChronoUnit.MINUTES), 6000, 0),
                sample(end.minus(30, ChronoUnit.MINUTES), 6000, 0),
                sample(end.plus(30, ChronoUnit.MINUTES), 10000, 0)));
        var result = service.getHeatmap(1, 7, monday, "UTC");
        assertEquals(3, cell(result, monday, 0).kwh(), 0.000001);
        assertEquals(2, cell(result, monday.plusDays(6), 23).kwh(), 0.000001);
        assertEquals(50, cell(result, monday, 0).coveragePercent(), 0.000001);
        assertTrue(cell(result, monday, 0).estimated());
        assertEquals(1, result.excludedIntervals());
    }

    @Test
    void splitsAnIntervalAcrossHoursWithoutLosingEnergy() {
        Instant start = monday.atStartOfDay(ZoneOffset.UTC).toInstant().plus(45, ChronoUnit.MINUTES);
        givenReadings(monday, "UTC", List.of(sample(start, 0, 0),
                sample(start.plus(30, ChronoUnit.MINUTES), 2000, 0)));
        var result = service.getHeatmap(1, 7, monday, "UTC");
        assertEquals(1, cell(result, monday, 0).kwh(), 0.000001);
        assertEquals(1, cell(result, monday, 1).kwh(), 0.000001);
        assertEquals(25, cell(result, monday, 1).coveragePercent(), 0.000001);
    }

    @Test
    void distinguishesMeasuredZeroFromNoDataAndSkipsDailyReadings() {
        Instant start = monday.atStartOfDay(ZoneOffset.UTC).toInstant();
        givenReadings(monday, "UTC", List.of(sample(start, 1000, 0),
                sample(start.plus(1, ChronoUnit.HOURS), 1000, 0),
                sample(start.plus(1, ChronoUnit.DAYS), 25000, 0)));
        var result = service.getHeatmap(1, 7, monday, "UTC");
        assertEquals(0, cell(result, monday, 0).kwh());
        assertNull(cell(result, monday, 1).kwh());
        assertNull(cell(result, monday.plusDays(1), 0).kwh());
        assertEquals(1, result.excludedIntervals());
    }

    @Test
    void doesNotPretendCounterResetsOrInvalidCountersAreZeroConsumption() {
        meter.setCoefficient(2.0);
        Instant start = monday.atStartOfDay(ZoneOffset.UTC).toInstant();
        givenReadings(monday, "UTC", List.of(sample(start, 10000, 0),
                sample(start.plus(15, ChronoUnit.MINUTES), 0, 0),
                sample(start.plus(30, ChronoUnit.MINUTES), Double.NaN, 0)));
        var result = service.getHeatmap(1, 7, monday, "UTC");
        assertNull(cell(result, monday, 0).kwh());
        assertEquals(2, result.excludedIntervals());
    }

    @Test
    void usesRequestedLocalWeekRatherThanUtcWeekdays() {
        Instant start = monday.atStartOfDay(ZoneId.of("Europe/Sofia")).toInstant();
        assertEquals(DayOfWeek.SUNDAY, start.atZone(ZoneOffset.UTC).getDayOfWeek());
        givenReadings(monday, "Europe/Sofia", List.of(sample(start, 0, 0),
                sample(start.plus(1, ChronoUnit.HOURS), 1000, 0)));
        var result = service.getHeatmap(1, 7, monday, "Europe/Sofia");
        assertEquals(1, cell(result, monday, 0).kwh());
        assertEquals(100, cell(result, monday, 0).coveragePercent());
    }

    @Test
    void handlesMissingSpringHourWithoutInventingConsumption() {
        LocalDate week = LocalDate.of(2026, 3, 23);
        LocalDate sunday = week.plusDays(6);
        Instant start = sunday.atTime(2, 0).atZone(ZoneId.of("Europe/Sofia")).toInstant();
        givenReadings(week, "Europe/Sofia", List.of(sample(start, 0, 0),
                sample(start.plus(1, ChronoUnit.HOURS), 1000, 0)));
        var result = service.getHeatmap(1, 7, week, "Europe/Sofia");
        assertEquals(168, result.cells().size());
        assertEquals(1, cell(result, sunday, 2).kwh());
        assertEquals(100, cell(result, sunday, 2).coveragePercent());
        assertNull(cell(result, sunday, 3).kwh());
    }

    @Test
    void combinesBothRepeatedAutumnHoursAndCountsTheirCoverage() {
        LocalDate week = LocalDate.of(2026, 10, 19);
        LocalDate sunday = week.plusDays(6);
        Instant start = sunday.atTime(3, 0).atZone(ZoneId.of("Europe/Sofia"))
                .withEarlierOffsetAtOverlap().toInstant();
        givenReadings(week, "Europe/Sofia", List.of(sample(start, 0, 0),
                sample(start.plus(1, ChronoUnit.HOURS), 2000, 0),
                sample(start.plus(2, ChronoUnit.HOURS), 5000, 0)));
        var result = service.getHeatmap(1, 7, week, "Europe/Sofia");
        assertEquals(5, cell(result, sunday, 3).kwh());
        assertEquals(100, cell(result, sunday, 3).coveragePercent());
        assertNull(cell(result, sunday, 4).kwh());
    }

    @Test
    void doesNotTurnTheFirstCumulativeReadingIntoConsumption() {
        givenReadings(monday, "UTC", List.of(sample(monday.atStartOfDay(ZoneOffset.UTC).toInstant(), 100000, 0)));
        assertTrue(service.getHeatmap(1, 7, monday, "UTC").cells().stream().allMatch(cell -> cell.kwh() == null));
    }

    @Test
    void rejectsAnotherCompanysMeterBeforeReadingAnyHistory() {
        var error = assertThrows(ResponseStatusException.class,
                () -> service.getHeatmap(2, 7, monday, "UTC"));
        assertEquals(404, error.getStatusCode().value());
        verifyNoInteractions(readings);
    }

    @Test
    void validatesTimeZoneAndWeekStart() {
        when(meters.findByIdAndCompany_Id(7, 1)).thenReturn(Optional.of(meter));
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.getHeatmap(1, 7, monday, "invalid/zone")).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.getHeatmap(1, 7, null, "UTC")).getStatusCode().value());
        verifyNoInteractions(readings);
    }
}
