package com.example.energier.server.service;

import com.example.energier.server.model.request.GroupEnergyCalculationConfig;
import com.example.energier.server.model.request.GroupEnergyCalculationConfig.*;
import com.example.energier.server.model.responce.GroupEnergyCalculationResponse;
import com.example.energier.server.model.responce.GroupEnergyCalculationResponse.*;
import com.example.energier.server.persistence.*;
import com.example.energier.server.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.server.ResponseStatusException;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
@RequiredArgsConstructor
public class GroupEnergyCalculationService {
    private final GroupNodeRepository groups;
    private final ElectricMeterRepository meters;
    private final ElectricMeterEnergyReadingRepository readings;
    private final SolarPanelRepository panels;
    private final SolarReadingRepository solarReadings;
    private final ObjectMapper json;

    public Settings settings(Integer companyId, Integer groupId) {
        GroupNode group = group(companyId, groupId);
        List<SourceOption> sources = new ArrayList<>();
        meters.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(m -> !Boolean.TRUE.equals(m.getArchived()))
                .forEach(m -> sources.add(new SourceOption("ELECTRIC", m.getId(), m.getName())));
        panels.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(p -> !Boolean.TRUE.equals(p.getArchived()))
                .forEach(p -> sources.add(new SourceOption("SOLAR", p.getId(), p.getName())));
        return new Settings(config(group), sources);
    }

    @Transactional
    public Settings save(Integer companyId, Integer groupId, GroupEnergyCalculationConfig input) {
        GroupNode group = group(companyId, groupId);
        if (Boolean.TRUE.equals(group.getArchived())) throw bad("Archived groups cannot be configured");
        if (input == null || input.enabled() == null || input.terms() == null || input.terms().size() > 32)
            throw bad("enabled and at most 32 terms are required");
        if (input.enabled() && input.terms().isEmpty()) throw bad("At least one source is required");
        boolean disablingStoredFormula = !input.enabled() && input.terms().equals(config(group).terms());
        Set<String> seen = new HashSet<>();
        for (Term term : input.terms()) {
            if (term == null || term.source() == null || term.operation() == null
                    || term.sourceId() == null || term.sourceId() <= 0) throw bad("Invalid energy source");
            if (!seen.add(term.source() + ":" + term.sourceId())) throw bad("Duplicate energy source");
            if (disablingStoredFormula) continue;
            // Validate ownership even when disabled; archived sources may be retained while disabling.
            if (term.source() == Source.SOLAR_YIELD) {
                SolarPanel panel = panel(companyId, term.sourceId());
                if (input.enabled() && Boolean.TRUE.equals(panel.getArchived())) throw bad("Solar source is archived");
            } else {
                ElectricMeter meter = meter(companyId, term.sourceId());
                if (input.enabled() && Boolean.TRUE.equals(meter.getArchived())) throw bad("Electric source is archived");
            }
        }
        try {
            group.setEnergyCalculationJson(json.writeValueAsString(input));
        } catch (JsonProcessingException e) { throw new IllegalStateException("Cannot store group formula", e); }
        group.setEnergyCalculationEnabled(input.enabled());
        groups.saveAndFlush(group);
        return settings(companyId, groupId);
    }

    public GroupEnergyCalculationResponse calculate(Integer companyId, Integer groupId,
                                                    LocalDate from, LocalDate to, String zoneName) {
        GroupNode group = group(companyId, groupId);
        ZoneId zone;
        try { zone = ZoneId.of(zoneName); } catch (DateTimeException | NullPointerException e) { throw bad("Invalid time zone"); }
        if (from == null || to == null || !to.isAfter(from) || ChronoUnit.DAYS.between(from, to) > 366)
            throw bad("Use an inclusive start and exclusive end within 366 days");
        GroupEnergyCalculationConfig config = config(group);
        if (!Boolean.TRUE.equals(config.enabled())) return new GroupEnergyCalculationResponse(groupId, false,
                "DISABLED", from, to, zone.getId(), null, List.of(), List.of());

        List<Component> components = new ArrayList<>();
        List<Series> series = new ArrayList<>();
        for (Term term : config.terms()) {
            Series source;
            try {
                source = term.source() == Source.SOLAR_YIELD
                        ? solar(companyId, term.sourceId(), from, to, zone)
                        : electric(companyId, term.sourceId(), term.source(), from, to, zone);
            } catch (ResponseStatusException e) {
                if (e.getStatusCode().value() != 404) throw e;
                source = new Series("#" + term.sourceId(), new TreeMap<>(), "SOURCE_UNAVAILABLE");
            }
            series.add(source);
            Double value = source.issue == null && !source.days.isEmpty()
                    ? source.days.values().stream().mapToDouble(Double::doubleValue).sum() : null;
            if (value != null && !Double.isFinite(value)) value = null;
            double sign = term.operation() == Operation.ADD ? 1 : -1;
            components.add(new Component(term, source.name, value, value == null ? null : value * sign,
                    value == null ? (source.issue == null ? "NO_DATA" : source.issue) : null, source.days.size()));
        }
        boolean complete = !components.isEmpty() && components.stream().allMatch(c -> c.kwh() != null);
        Double total = complete ? components.stream().mapToDouble(Component::contributionKwh).sum() : null;
        if (total != null && !Double.isFinite(total)) { total = null; complete = false; }
        List<Day> daily = new ArrayList<>();
        for (LocalDate day = from; day.isBefore(to); day = day.plusDays(1)) {
            double value = 0;
            boolean available = !series.isEmpty();
            for (int i = 0; i < series.size(); i++) {
                Double part = series.get(i).issue == null ? series.get(i).days.get(day) : null;
                if (part == null) { available = false; break; }
                value += part * (config.terms().get(i).operation() == Operation.ADD ? 1 : -1);
            }
            daily.add(new Day(day, available && Double.isFinite(value) ? value : null));
        }
        // Missing days are not zero. A partial sum is still useful when every selected
        // source has data and at least one complete day exists; expose it with INCOMPLETE
        // status so callers show the calculation with a visible data-quality warning.
        boolean fullCoverage = complete && daily.stream().allMatch(d -> d.kwh() != null);
        boolean hasCompleteDay = daily.stream().anyMatch(d -> d.kwh() != null);
        Double availableTotal = total != null && hasCompleteDay ? total : null;
        return new GroupEnergyCalculationResponse(groupId, true,
                fullCoverage ? "COMPLETE" : "INCOMPLETE", from, to, zone.getId(), availableTotal, components, daily);
    }

    private Series electric(Integer companyId, Integer id, Source source, LocalDate from, LocalDate to, ZoneId zone) {
        ElectricMeter meter = meter(companyId, id);
        if (Boolean.TRUE.equals(meter.getArchived())) return missing(meter.getName(), "SOURCE_UNAVAILABLE");
        Instant start = from.atStartOfDay(zone).toInstant(), end = to.atStartOfDay(zone).toInstant();
        var records = readings.findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThanOrderByCreatedOnAsc(id, start, end);
        ElectricMeterEnergyReading previous = readings.findFirstByMeter_IdAndCreatedOnLessThanOrderByCreatedOnDesc(id, start).orElse(null);
        Map<LocalDate, Double> days = new TreeMap<>();
        for (ElectricMeterEnergyReading current : records) {
            if (previous != null) {
                double first = counter(current, source, true) - counter(previous, source, true);
                double second = counter(current, source, false) - counter(previous, source, false);
                if (!Double.isFinite(first) || !Double.isFinite(second) || first < 0 || second < 0)
                    return missing(meter.getName(), "COUNTER_RESET");
                double value = meter.applyCoefficient(first + second) / 1000.0;
                if (!Double.isFinite(value) || value < 0) return missing(meter.getName(), "INVALID_DATA");
                days.merge(current.getCreatedOn().atZone(zone).toLocalDate(), value, Double::sum);
            }
            previous = current;
        }
        return new Series(meter.getName(), days, null);
    }

    private double counter(ElectricMeterEnergyReading r, Source source, boolean tariff1) {
        return source == Source.ACTIVE_IMPORT
                ? (tariff1 ? r.getTotalActiveEnergyImportTariff1() : r.getTotalActiveEnergyImportTariff2())
                : (tariff1 ? r.getTotalActiveEnergyExportTariff1() : r.getTotalActiveEnergyExportTariff2());
    }

    private Series solar(Integer companyId, Integer id, LocalDate from, LocalDate to, ZoneId zone) {
        SolarPanel panel = panel(companyId, id);
        if (Boolean.TRUE.equals(panel.getArchived())) return missing(panel.getName(), "SOURCE_UNAVAILABLE");
        Instant end = to.atStartOfDay(zone).toInstant();
        Map<LocalDate, Double> days = new TreeMap<>();
        for (SolarReading row : solarReadings.findByPanel_IdAndRecordedOnGreaterThanEqualAndRecordedOnLessThanOrderByRecordedOnAsc(
                id, from.atStartOfDay(zone).toInstant(), end)) {
            // Power (W/kW/MW) is not energy. Only explicitly labelled yields participate.
            Double factor = switch (row.getUnit() == null ? "" : row.getUnit()) {
                case "Wh" -> 0.001; case "kWh" -> 1.0; case "MWh" -> 1000.0; default -> null;
            };
            if (factor == null) continue;
            double value = row.getPowerOutput() * factor;
            if (!Double.isFinite(value) || value < 0) return missing(panel.getName(), "INVALID_DATA");
            days.merge(row.getRecordedOn().atZone(zone).toLocalDate(), value, Double::sum);
        }
        return new Series(panel.getName(), days, null);
    }

    private GroupEnergyCalculationConfig config(GroupNode group) {
        if (!Boolean.TRUE.equals(group.getEnergyCalculationEnabled())) {
            if (group.getEnergyCalculationJson() == null) return new GroupEnergyCalculationConfig(false, List.of());
        }
        try {
            var stored = json.readValue(group.getEnergyCalculationJson(), GroupEnergyCalculationConfig.class);
            return new GroupEnergyCalculationConfig(Boolean.TRUE.equals(group.getEnergyCalculationEnabled()), stored.terms());
        } catch (JsonProcessingException | IllegalArgumentException e) {
            throw new IllegalStateException("Invalid persisted group formula", e);
        }
    }

    private GroupNode group(Integer companyId, Integer id) {
        return groups.findByIdAndCompany_IdAndModule(id, companyId, GroupModule.ELECTRIC)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Electric group not found"));
    }
    private ElectricMeter meter(Integer companyId, Integer id) {
        return meters.findByIdAndCompany_Id(id, companyId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Electric source not found"));
    }
    private SolarPanel panel(Integer companyId, Integer id) {
        return panels.findByIdAndCompany_Id(id, companyId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Solar source not found"));
    }
    private Series missing(String name, String issue) { return new Series(name, new TreeMap<>(), issue); }
    private record Series(String name, Map<LocalDate, Double> days, String issue) {}
    private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
