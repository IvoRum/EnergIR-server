package com.example.energier.server.service;

import com.example.energier.server.model.KpiCode;
import com.example.energier.server.model.ProductionKpiGroup;
import com.example.energier.server.model.responce.EnergyKpiResponse;
import com.example.energier.server.model.responce.KpiMonthlyResponse;
import com.example.energier.server.model.responce.KpiPeriodValueResponse;
import com.example.energier.server.model.responce.KpiValueResponse;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.persistence.ElectricMeterEnergyUsageData;
import com.example.energier.server.persistence.GasMeter;
import com.example.energier.server.persistence.GasReading;
import com.example.energier.server.persistence.ProductionRecord;
import com.example.energier.server.persistence.ProductGroup;
import com.example.energier.server.persistence.WaterMeter;
import com.example.energier.server.persistence.WaterReading;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.repository.GasMeterRepository;
import com.example.energier.server.repository.GasReadingRepository;
import com.example.energier.server.repository.ProductGroupRepository;
import com.example.energier.server.repository.ProductionRecordRepository;
import com.example.energier.server.repository.WaterMeterRepository;
import com.example.energier.server.repository.WaterReadingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * ISO 50001-style energy KPIs.
 *
 * <p>Every KPI is {@code energy / production}. Water, gas and total electricity
 * use total production. Each electric meter can carry one of the ELECTRICITY_*
 * categories, which selects the ISO production denominator and target.</p>
 */
@Service
@Transactional
@RequiredArgsConstructor
public class KpiService {

    private static final double KWH_DIVISOR = 1000.0;
    private static final double KG_PER_TON = 1000.0;
    private static final double CUBIC_METERS_PER_LITER = 0.001;
    private static final double CUBIC_METERS_PER_GALLON = 0.003785411784;

    private final ElectricMeterRepository electricMeterRepository;
    private final ElectricMeterEnergyReadingRepository electricReadingRepository;
    private final ElectricMeterEnergyUsageService usageService;
    private final WaterMeterRepository waterMeterRepository;
    private final WaterReadingRepository waterReadingRepository;
    private final GasMeterRepository gasMeterRepository;
    private final GasReadingRepository gasReadingRepository;
    private final ProductionRecordRepository productionRecordRepository;
    private final ProductGroupRepository productGroupRepository;
    private final KpiTargetService targetService;

    public EnergyKpiResponse getEnergyKpis(Integer companyId, Integer year, Integer month) {
        int effectiveYear = requireYear(year);
        int effectiveMonth = requireMonth(month);
        ZoneId zone = ZoneId.systemDefault();

        LocalDate firstDay = LocalDate.of(effectiveYear, effectiveMonth, 1);
        LocalDate lastDay = firstDay.withDayOfMonth(firstDay.lengthOfMonth());
        Instant monthFrom = firstDay.atStartOfDay(zone).toInstant();
        Instant monthTo = lastDay.plusDays(1).atStartOfDay(zone).toInstant();
        Instant yearFrom = LocalDate.of(effectiveYear, 1, 1).atStartOfDay(zone).toInstant();
        Instant yearTo = LocalDate.of(effectiveYear + 1, 1, 1).atStartOfDay(zone).toInstant();

        List<String> warnings = new ArrayList<>();

        List<ElectricMeter> electricMeters = electricMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();
        ElectricMeter mainMeter = electricMeters.stream()
                .filter(meter -> Boolean.TRUE.equals(meter.getMain()))
                .findFirst()
                .orElse(null);

        Map<Integer, MonthlyValue> totalElectric = newMonthMap();
        Map<Integer, MonthlyValue> sumElectricMeters = newMonthMap();
        Map<Integer, Map<Integer, MonthlyValue>> electricByMeter = new LinkedHashMap<>();

        for (ElectricMeter meter : electricMeters) {
            Map<Integer, MonthlyValue> byMonth = newMonthMap();
            List<ElectricMeterEnergyReading> readings = electricReadingRepository
                    .findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThanOrderByCreatedOnAsc(
                            meter.getId(), yearFrom, yearTo);
            Map<Long, ElectricMeterEnergyUsageData> usageByReading = usageService.ensureFor(readings);

            for (ElectricMeterEnergyReading reading : readings) {
                ElectricMeterEnergyUsageData usage = usageByReading.get(reading.getId());
                if (usage == null) {
                    continue;
                }
                var response = usageService.toResponse(usage);
                double kwh = (response.getTotalActiveEnergyImportTariff1()
                        + response.getTotalActiveEnergyImportTariff2()) / KWH_DIVISOR;
                int readingMonth = reading.getCreatedOn().atZone(zone).getMonthValue();
                byMonth.get(readingMonth).add(kwh);
                sumElectricMeters.get(readingMonth).add(kwh);
                if (mainMeter == null || mainMeter.getId().equals(meter.getId())) {
                    totalElectric.get(readingMonth).add(kwh);
                }
            }
            electricByMeter.put(meter.getId(), byMonth);
        }

        if (electricMeters.isEmpty()) {
            warnings.add("No active electric meters.");
        } else if (mainMeter != null && !hasData(totalElectric, effectiveMonth)) {
            warnings.add("The main electric meter has no readings in the selected period.");
        }

        if (mainMeter != null && hasData(totalElectric, effectiveMonth) && hasData(sumElectricMeters, effectiveMonth)) {
            double difference = sumMonths(totalElectric, effectiveMonth)
                    - sumMonths(sumElectricMeters, effectiveMonth);
            if (Math.abs(difference) > 0.001) {
                warnings.add("Main meter total differs from the sum of active electric meters by "
                        + round(difference, 3) + " kWh (YTD).");
            }
        }

        Map<Integer, MonthlyValue> water = newMonthMap();
        Set<String> unsupportedWaterUnits = new TreeSet<>();
        List<WaterMeter> waterMeters = waterMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();
        for (WaterMeter meter : waterMeters) {
            List<WaterReading> readings = waterReadingRepository
                    .findByMeter_IdAndRecordedOnGreaterThanEqualAndRecordedOnLessThanOrderByRecordedOnAsc(
                            meter.getId(), yearFrom, yearTo);
            for (WaterReading reading : readings) {
                Double cubicMeters = waterToCubicMeters(reading.getValue(), meter.getUnit());
                if (cubicMeters == null) {
                    unsupportedWaterUnits.add(meter.getUnit());
                    continue;
                }
                int readingMonth = reading.getRecordedOn().atZone(zone).getMonthValue();
                water.get(readingMonth).add(cubicMeters);
            }
        }
        if (waterMeters.isEmpty()) {
            warnings.add("No active water meters.");
        }
        if (!unsupportedWaterUnits.isEmpty()) {
            warnings.add("Water units not converted to m3 and excluded: "
                    + String.join(", ", unsupportedWaterUnits));
        }

        Map<Integer, MonthlyValue> gas = newMonthMap();
        Set<String> unsupportedGasUnits = new TreeSet<>();
        List<GasMeter> gasMeters = gasMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();
        for (GasMeter meter : gasMeters) {
            List<GasReading> readings = gasReadingRepository
                    .findByMeter_IdAndRecordedOnGreaterThanEqualAndRecordedOnLessThanOrderByRecordedOnAsc(
                            meter.getId(), yearFrom, yearTo);
            for (GasReading reading : readings) {
                Double cubicMeters = gasToCubicMeters(reading.getValue(), meter.getUnit());
                if (cubicMeters == null) {
                    unsupportedGasUnits.add(meter.getUnit());
                    continue;
                }
                int readingMonth = reading.getRecordedOn().atZone(zone).getMonthValue();
                gas.get(readingMonth).add(cubicMeters);
            }
        }
        if (gasMeters.isEmpty()) {
            warnings.add("No active gas meters.");
        }
        if (!unsupportedGasUnits.isEmpty()) {
            warnings.add("Gas units not converted to m3 and excluded: "
                    + String.join(", ", unsupportedGasUnits));
        }

        List<ProductGroup> productGroups = productGroupRepository
                .findAllByCompany_IdOrderByIdAsc(companyId);
        boolean hasMkpGroup = productGroups.stream()
                .anyMatch(group -> group.getKpiGroup() == ProductionKpiGroup.MKP);
        boolean hasUhtGroup = productGroups.stream()
                .anyMatch(group -> group.getKpiGroup() == ProductionKpiGroup.UHT);
        if (!hasMkpGroup) {
            warnings.add("No product group is tagged MKP; MKP and Cold rooms production is zero.");
        }
        if (!hasUhtGroup) {
            warnings.add("No product group is tagged UHT; UHT production is zero.");
        }

        Map<Integer, ProductionAccumulator> production = newProductionMap();
        List<ProductionRecord> records = productionRecordRepository
                .findForCompanyBetween(companyId, yearFrom, yearTo);
        for (ProductionRecord record : records) {
            int readingMonth = record.getRecordedOn().atZone(zone).getMonthValue();
            ProductionKpiGroup group = record.getProduct().getGroup() == null
                    ? null
                    : record.getProduct().getGroup().getKpiGroup();
            production.get(readingMonth).add(
                    record.getQuantity(),
                    normalizeUnit(record.getProduct().getUnit()),
                    group);
        }
        if (records.isEmpty()) {
            warnings.add("No production records in " + effectiveYear + ".");
        } else if (productionIncomplete(production, effectiveMonth)) {
            warnings.add("Some production is not in kilograms or tons; only kg-equivalent production is used. See productionByUnit.");
        }

        Map<KpiCode, Map<Integer, Double>> targets = targetService.effectiveTargets(companyId, effectiveYear);

        KpiValueResponse waterKpi = buildValue(
                effectiveYear,
                effectiveMonth,
                KpiCode.WATER,
                water,
                production,
                targets,
                null,
                null,
                waterMeters.size(),
                hasMkpGroup,
                hasUhtGroup,
                new ArrayList<>());

        KpiValueResponse gasKpi = buildValue(
                effectiveYear,
                effectiveMonth,
                KpiCode.GAS,
                gas,
                production,
                targets,
                null,
                null,
                gasMeters.size(),
                hasMkpGroup,
                hasUhtGroup,
                new ArrayList<>());

        KpiValueResponse electricityKpi = buildValue(
                effectiveYear,
                effectiveMonth,
                KpiCode.ELECTRICITY,
                totalElectric,
                production,
                targets,
                null,
                null,
                electricMeters.size(),
                hasMkpGroup,
                hasUhtGroup,
                new ArrayList<>());

        List<KpiValueResponse> categoryRows = new ArrayList<>();
        for (KpiCode code : KpiCode.values()) {
            if (!code.isElectricMeterCategory()) {
                continue;
            }
            Map<Integer, MonthlyValue> categoryEnergy = newMonthMap();
            int meterCount = 0;
            for (ElectricMeter meter : electricMeters) {
                if (meter.getKpiCategory() != code) {
                    continue;
                }
                meterCount++;
                Map<Integer, MonthlyValue> meterEnergy = electricByMeter.get(meter.getId());
                for (int m = 1; m <= 12; m++) {
                    categoryEnergy.get(m).add(meterEnergy.get(m).value, meterEnergy.get(m).hasData);
                }
            }
            List<String> rowWarnings = new ArrayList<>();
            if (meterCount == 0) {
                rowWarnings.add("No electric meter is assigned to " + code.name() + ".");
            }
            categoryRows.add(buildValue(
                    effectiveYear,
                    effectiveMonth,
                    code,
                    categoryEnergy,
                    production,
                    targets,
                    null,
                    null,
                    meterCount,
                    hasMkpGroup,
                    hasUhtGroup,
                    rowWarnings));
        }

        List<KpiValueResponse> meterRows = new ArrayList<>();
        for (ElectricMeter meter : electricMeters) {
            if (meter.getKpiCategory() == null) {
                continue;
            }
            List<String> rowWarnings = new ArrayList<>();
            if (!hasData(electricByMeter.get(meter.getId()), effectiveMonth)) {
                rowWarnings.add("This meter has no readings in the selected period.");
            }
            meterRows.add(buildValue(
                    effectiveYear,
                    effectiveMonth,
                    meter.getKpiCategory(),
                    electricByMeter.get(meter.getId()),
                    production,
                    targets,
                    meter.getId(),
                    meter.getName(),
                    1,
                    hasMkpGroup,
                    hasUhtGroup,
                    rowWarnings));
        }

        return EnergyKpiResponse.builder()
                .year(effectiveYear)
                .month(effectiveMonth)
                .monthFrom(monthFrom)
                .monthTo(monthTo)
                .ytdFrom(yearFrom)
                .ytdTo(monthTo)
                .water(waterKpi)
                .gas(gasKpi)
                .electricity(electricityKpi)
                .electricityCategories(categoryRows)
                .electricityMeters(meterRows)
                .warnings(warnings)
                .build();
    }

    // ── KPI assembly ─────────────────────────────────────────────────────────

    private KpiValueResponse buildValue(
            int year,
            int selectedMonth,
            KpiCode code,
            Map<Integer, MonthlyValue> energyByMonth,
            Map<Integer, ProductionAccumulator> productionByMonth,
            Map<KpiCode, Map<Integer, Double>> targets,
            Integer meterId,
            String meterName,
            Integer meterCount,
            boolean hasMkpGroup,
            boolean hasUhtGroup,
            List<String> extraWarnings
    ) {
        List<KpiMonthlyResponse> monthly = new ArrayList<>(12);
        for (int month = 1; month <= 12; month++) {
            monthly.add(KpiMonthlyResponse.builder()
                    .month(month)
                    .value(periodValue(
                            code,
                            energyByMonth.get(month),
                            productionByMonth.get(month),
                            targetFor(targets, code, month)))
                    .build());
        }

        KpiPeriodValueResponse monthValue = monthly.get(selectedMonth - 1).getValue();
        KpiPeriodValueResponse ytdValue = buildYtd(
                selectedMonth, code, energyByMonth, productionByMonth, targets);

        List<String> rowWarnings = new ArrayList<>(extraWarnings);
        if (!hasData(energyByMonth, selectedMonth)) {
            rowWarnings.add("No energy readings in the selected period.");
        }
        if (code.getDenominator() == KpiCode.Denominator.MKP && !hasMkpGroup) {
            rowWarnings.add("No product group is tagged MKP.");
        }
        if (code.getDenominator() == KpiCode.Denominator.UHT && !hasUhtGroup) {
            rowWarnings.add("No product group is tagged UHT.");
        }
        if (code.getDenominator() != KpiCode.Denominator.TOTAL
                && !denominatorComplete(code, ytdProduction(selectedMonth, productionByMonth))) {
            rowWarnings.add("Production for this denominator contains non-kg units.");
        }

        return KpiValueResponse.builder()
                .code(code.name())
                .name(meterName != null ? meterName : code.getDisplayName())
                .meterId(meterId)
                .meterName(meterName)
                .meterCount(meterCount)
                .unit(code.getUnit())
                .month(monthValue)
                .ytd(ytdValue)
                .monthly(monthly)
                .warnings(rowWarnings)
                .build();
    }

    private KpiPeriodValueResponse buildYtd(
            int selectedMonth,
            KpiCode code,
            Map<Integer, MonthlyValue> energyByMonth,
            Map<Integer, ProductionAccumulator> productionByMonth,
            Map<KpiCode, Map<Integer, Double>> targets
    ) {
        MonthlyValue ytdEnergy = new MonthlyValue();
        for (int month = 1; month <= selectedMonth; month++) {
            ytdEnergy.add(energyByMonth.get(month).value, energyByMonth.get(month).hasData);
        }

        ProductionAccumulator ytdProduction = ytdProduction(selectedMonth, productionByMonth);
        Double target = weightedTarget(code, selectedMonth, productionByMonth, targets);
        return periodValue(code, ytdEnergy, ytdProduction, target);
    }

    private KpiPeriodValueResponse periodValue(
            KpiCode code,
            MonthlyValue energy,
            ProductionAccumulator production,
            Double target
    ) {
        double productionKg = denominatorValue(code, production);
        boolean productionComplete = denominatorComplete(code, production);
        Double actual = null;
        Double deviation = null;
        Double deviationPercent = null;
        String status;

        if (!energy.hasData) {
            status = "NO_DATA";
        } else if (productionKg <= 0) {
            status = "NO_PRODUCTION";
        } else if (!productionComplete) {
            status = "INCOMPLETE_PRODUCTION";
        } else {
            actual = round(energy.value / productionKg, 6);
            if (target == null) {
                status = "NO_TARGET";
            } else {
                deviation = round((actual - target) / target, 6);
                deviationPercent = round(deviation * 100.0, 2);
                if (deviation < 0) {
                    status = "UNDER_TARGET";
                } else if (deviation > 0) {
                    status = "OVER_TARGET";
                } else {
                    status = "ON_TARGET";
                }
            }
        }

        return KpiPeriodValueResponse.builder()
                .energy(round(energy.value, 3))
                .energyUnit(code.getEnergyUnit())
                .productionKg(round(productionKg, 3))
                .productionByUnit(new TreeMap<>(denominatorByUnit(code, production)))
                .productionComplete(productionComplete)
                .actual(actual)
                .target(target)
                .deviation(deviation)
                .deviationPercent(deviationPercent)
                .status(status)
                .build();
    }

    // ── production helpers ───────────────────────────────────────────────────

    private ProductionAccumulator ytdProduction(
            int selectedMonth,
            Map<Integer, ProductionAccumulator> productionByMonth
    ) {
        ProductionAccumulator ytd = new ProductionAccumulator();
        for (int month = 1; month <= selectedMonth; month++) {
            ProductionAccumulator monthProduction = productionByMonth.get(month);
            ytd.totalKg += monthProduction.totalKg;
            ytd.mkpKg += monthProduction.mkpKg;
            ytd.uhtKg += monthProduction.uhtKg;
            ytd.totalComplete &= monthProduction.totalComplete;
            ytd.mkpComplete &= monthProduction.mkpComplete;
            ytd.uhtComplete &= monthProduction.uhtComplete;
            mergeByUnit(ytd.totalByUnit, monthProduction.totalByUnit);
            mergeByUnit(ytd.mkpByUnit, monthProduction.mkpByUnit);
            mergeByUnit(ytd.uhtByUnit, monthProduction.uhtByUnit);
        }
        return ytd;
    }

    private double denominatorValue(KpiCode code, ProductionAccumulator production) {
        return switch (code.getDenominator()) {
            case TOTAL -> production.totalKg;
            case MKP -> production.mkpKg;
            case UHT -> production.uhtKg;
        };
    }

    private boolean denominatorComplete(KpiCode code, ProductionAccumulator production) {
        return switch (code.getDenominator()) {
            case TOTAL -> production.totalComplete;
            case MKP -> production.mkpComplete;
            case UHT -> production.uhtComplete;
        };
    }

    private Map<String, Double> denominatorByUnit(KpiCode code, ProductionAccumulator production) {
        return switch (code.getDenominator()) {
            case TOTAL -> production.totalByUnit;
            case MKP -> production.mkpByUnit;
            case UHT -> production.uhtByUnit;
        };
    }

    private Double weightedTarget(
            KpiCode code,
            int selectedMonth,
            Map<Integer, ProductionAccumulator> productionByMonth,
            Map<KpiCode, Map<Integer, Double>> targets
    ) {
        double weighted = 0.0;
        double weight = 0.0;
        double sum = 0.0;
        int count = 0;

        for (int month = 1; month <= selectedMonth; month++) {
            Double target = targetFor(targets, code, month);
            if (target == null) {
                continue;
            }
            sum += target;
            count++;
            double production = Math.max(0.0, denominatorValue(code, productionByMonth.get(month)));
            if (production > 0) {
                weighted += target * production;
                weight += production;
            }
        }

        if (count == 0) {
            return null;
        }
        return weight > 0 ? round(weighted / weight, 6) : round(sum / count, 6);
    }

    private Double targetFor(Map<KpiCode, Map<Integer, Double>> targets, KpiCode code, int month) {
        Map<Integer, Double> byMonth = targets.get(code);
        return byMonth == null ? null : byMonth.get(month);
    }

    private boolean productionIncomplete(
            Map<Integer, ProductionAccumulator> productionByMonth,
            int selectedMonth
    ) {
        for (int month = 1; month <= selectedMonth; month++) {
            if (!productionByMonth.get(month).totalComplete) {
                return true;
            }
        }
        return false;
    }

    private void mergeByUnit(Map<String, Double> target, Map<String, Double> source) {
        source.forEach((unit, quantity) -> target.merge(unit, quantity, Double::sum));
    }

    // ── energy conversion ────────────────────────────────────────────────────

    private Double waterToCubicMeters(double value, String unit) {
        return switch (normalizeUnit(unit)) {
            case "cubic_meters", "cubic_metres", "m3", "m³" -> value;
            case "liters", "litres", "liter", "litre", "l" -> value * CUBIC_METERS_PER_LITER;
            case "milliliters", "millilitres", "ml" -> value / 1_000_000.0;
            case "gallons", "gallon", "gal" -> value * CUBIC_METERS_PER_GALLON;
            default -> null;
        };
    }

    private Double gasToCubicMeters(double value, String unit) {
        return switch (normalizeUnit(unit)) {
            case "cubic_meters", "cubic_metres", "m3", "m³" -> value;
            case "cubic_feet", "cubic_foot", "ft3" -> value * 0.028316846592;
            case "mcf" -> value * 28.316846592;
            // therms measure energy, not volume; they need a heat value and are excluded.
            default -> null;
        };
    }

    private String normalizeUnit(String unit) {
        return unit == null
                ? "unknown"
                : unit.trim().toLowerCase(Locale.ROOT)
                        .replace(' ', '_')
                        .replace('-', '_');
    }

    // ── small value holders ──────────────────────────────────────────────────

    private Map<Integer, MonthlyValue> newMonthMap() {
        Map<Integer, MonthlyValue> result = new LinkedHashMap<>();
        for (int month = 1; month <= 12; month++) {
            result.put(month, new MonthlyValue());
        }
        return result;
    }

    private Map<Integer, ProductionAccumulator> newProductionMap() {
        Map<Integer, ProductionAccumulator> result = new LinkedHashMap<>();
        for (int month = 1; month <= 12; month++) {
            result.put(month, new ProductionAccumulator());
        }
        return result;
    }

    private boolean hasData(Map<Integer, MonthlyValue> values, int lastMonth) {
        for (int month = 1; month <= lastMonth; month++) {
            if (values.get(month).hasData) {
                return true;
            }
        }
        return false;
    }

    private double sumMonths(Map<Integer, MonthlyValue> values, int lastMonth) {
        double total = 0.0;
        for (int month = 1; month <= lastMonth; month++) {
            total += values.get(month).value;
        }
        return total;
    }

    private int requireYear(Integer year) {
        int value = year == null ? LocalDate.now().getYear() : year;
        if (value < 2000 || value > 2100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Year must be between 2000 and 2100");
        }
        return value;
    }

    private int requireMonth(Integer month) {
        int value = month == null ? LocalDate.now().getMonthValue() : month;
        if (value < 1 || value > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Month must be between 1 and 12");
        }
        return value;
    }

    private double round(double value, int decimals) {
        return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }

    private static class MonthlyValue {
        private double value;
        private boolean hasData;

        void add(double amount) {
            value += amount;
            hasData = true;
        }

        void add(double amount, boolean hasData) {
            value += amount;
            this.hasData |= hasData;
        }
    }

    private static class ProductionAccumulator {
        private double totalKg;
        private double mkpKg;
        private double uhtKg;
        private boolean totalComplete = true;
        private boolean mkpComplete = true;
        private boolean uhtComplete = true;
        private final Map<String, Double> totalByUnit = new TreeMap<>();
        private final Map<String, Double> mkpByUnit = new TreeMap<>();
        private final Map<String, Double> uhtByUnit = new TreeMap<>();

        void add(double quantity, String unit, ProductionKpiGroup group) {
            totalByUnit.merge(unit, quantity, Double::sum);
            if (group == ProductionKpiGroup.MKP) {
                mkpByUnit.merge(unit, quantity, Double::sum);
            }
            if (group == ProductionKpiGroup.UHT) {
                uhtByUnit.merge(unit, quantity, Double::sum);
            }

            Double kg = toKgStatic(quantity, unit);
            if (kg == null) {
                totalComplete = false;
                if (group == ProductionKpiGroup.MKP) {
                    mkpComplete = false;
                }
                if (group == ProductionKpiGroup.UHT) {
                    uhtComplete = false;
                }
                return;
            }

            totalKg += kg;
            if (group == ProductionKpiGroup.MKP) {
                mkpKg += kg;
            }
            if (group == ProductionKpiGroup.UHT) {
                uhtKg += kg;
            }
        }

        private static Double toKgStatic(double quantity, String unit) {
            return switch (unit) {
                case "kilograms", "kilogram", "kg", "kgs" -> quantity;
                case "tons", "ton", "tonnes", "tonne", "t" -> quantity * KG_PER_TON;
                default -> null;
            };
        }
    }
}
