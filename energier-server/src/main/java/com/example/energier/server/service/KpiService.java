package com.example.energier.server.service;

import com.example.energier.server.model.KpiCode;
import com.example.energier.server.model.responce.EnergyKpiResponse;
import com.example.energier.server.model.responce.KpiGroupResponse;
import com.example.energier.server.model.responce.KpiMonthlyResponse;
import com.example.energier.server.model.responce.KpiPeriodValueResponse;
import com.example.energier.server.model.responce.KpiValueResponse;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.persistence.ElectricMeterEnergyUsageData;
import com.example.energier.server.persistence.GasMeter;
import com.example.energier.server.persistence.GasReading;
import com.example.energier.server.persistence.GroupMember;
import com.example.energier.server.persistence.GroupModule;
import com.example.energier.server.persistence.GroupNode;
import com.example.energier.server.persistence.KpiCategory;
import com.example.energier.server.persistence.KpiCategoryGasMeter;
import com.example.energier.server.persistence.KpiCategoryGasGroup;
import com.example.energier.server.persistence.KpiCategoryMeter;
import com.example.energier.server.persistence.KpiCategoryProductionGroup;
import com.example.energier.server.persistence.ProductionRecord;
import com.example.energier.server.persistence.UtilityCost;
import com.example.energier.server.persistence.WaterMeter;
import com.example.energier.server.persistence.WaterReading;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.repository.GasMeterRepository;
import com.example.energier.server.repository.GasReadingRepository;
import com.example.energier.server.repository.GroupMemberRepository;
import com.example.energier.server.repository.GroupNodeRepository;
import com.example.energier.server.repository.KpiCategoryGasMeterRepository;
import com.example.energier.server.repository.KpiCategoryGasGroupRepository;
import com.example.energier.server.repository.KpiCategoryMeterRepository;
import com.example.energier.server.repository.KpiCategoryProductionGroupRepository;
import com.example.energier.server.repository.KpiCategoryRepository;
import com.example.energier.server.repository.ProductionRecordRepository;
import com.example.energier.server.repository.UtilityCostRepository;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Energy KPIs.
 *
 * <p>Water, Gas and Electricity are the three fixed company-level metrics.
 * Electric meter breakdowns are entirely client-defined: categories live in
 * {@code kpi_category}, meters are assigned through {@code kpi_category_meter},
 * and optional production denominators are selected through
 * {@code kpi_category_production_group}.</p>
 */
@Service
@Transactional
@RequiredArgsConstructor
public class KpiService {

    private static final double KWH_DIVISOR = 1000.0;
    private static final double KG_PER_TON = 1000.0;
    private static final double CUBIC_METERS_PER_LITER = 0.001;
    private static final double CUBIC_METERS_PER_GALLON = 0.003785411784;
    /**
     * Standard natural-gas calorific value used only when the company has no
     * heat value configured for a month. A warning is returned in that case.
     */
    private static final double DEFAULT_GAS_HEAT_VALUE = 10.0;

    private final ElectricMeterRepository electricMeterRepository;
    private final ElectricMeterEnergyReadingRepository electricReadingRepository;
    private final ElectricMeterEnergyUsageService usageService;
    private final WaterMeterRepository waterMeterRepository;
    private final WaterReadingRepository waterReadingRepository;
    private final GasMeterRepository gasMeterRepository;
    private final GasReadingRepository gasReadingRepository;
    private final UtilityCostRepository utilityCostRepository;
    private final ProductionRecordRepository productionRecordRepository;
    private final GroupNodeRepository groupNodeRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final KpiCategoryRepository kpiCategoryRepository;
    private final KpiCategoryMeterRepository kpiCategoryMeterRepository;
    private final KpiCategoryGasMeterRepository kpiCategoryGasMeterRepository;
    private final KpiCategoryGasGroupRepository kpiCategoryGasGroupRepository;
    private final KpiCategoryProductionGroupRepository kpiCategoryProductionGroupRepository;
    private final KpiTargetService targetService;
    private final KpiCategoryTargetService categoryTargetService;
    private final GroupEnergyCalculationService groupEnergyCalculationService;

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

        List<ElectricMeter> activeMeters = electricMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();
        ElectricMeter mainMeter = activeMeters.stream()
                .filter(meter -> Boolean.TRUE.equals(meter.getMain()))
                .findFirst()
                .orElse(null);

        Map<Integer, Map<Integer, MonthlyValue>> energyByMeter = new HashMap<>();
        Map<Integer, MonthlyValue> totalElectric = newMonthMap();
        Map<Integer, MonthlyValue> sumElectricMeters = newMonthMap();
        for (ElectricMeter meter : activeMeters) {
            Map<Integer, MonthlyValue> byMonth = energyForMeter(meter, yearFrom, yearTo, zone);
            energyByMeter.put(meter.getId(), byMonth);
            for (int m = 1; m <= 12; m++) {
                sumElectricMeters.get(m).add(byMonth.get(m).value, byMonth.get(m).hasData);
                if (mainMeter == null || mainMeter.getId().equals(meter.getId())) {
                    totalElectric.get(m).add(byMonth.get(m).value, byMonth.get(m).hasData);
                }
            }
        }
        if (activeMeters.isEmpty()) {
            warnings.add("No active electric meters.");
        }

        Map<Integer, MonthlyValue> water = newMonthMap();
        List<WaterMeter> waterMeters = waterMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();
        Set<String> unsupportedWaterUnits = new TreeSet<>();
        for (WaterMeter meter : waterMeters) {
            for (WaterReading reading : waterReadingRepository
                    .findByMeter_IdAndRecordedOnGreaterThanEqualAndRecordedOnLessThanOrderByRecordedOnAsc(
                            meter.getId(), yearFrom, yearTo)) {
                Double cubicMeters = waterToCubicMeters(reading.getValue(), meter.getUnit());
                if (cubicMeters == null) {
                    unsupportedWaterUnits.add(meter.getUnit());
                    continue;
                }
                int m = reading.getRecordedOn().atZone(zone).getMonthValue();
                water.get(m).add(cubicMeters);
            }
        }
        if (waterMeters.isEmpty()) warnings.add("No active water meters.");
        if (!unsupportedWaterUnits.isEmpty()) {
            warnings.add("Water units not converted to m3 and excluded: "
                    + String.join(", ", unsupportedWaterUnits));
        }

        Map<Integer, MonthlyValue> gas = newMonthMap();
        Map<Integer, Double> gasHeatValues = new HashMap<>();
        for (int m = 1; m <= 12; m++) {
            UtilityCost cost = utilityCostRepository
                    .findByCompany_IdAndTypeAndYearAndMonth(companyId, "gas", effectiveYear, m)
                    .orElse(null);
            Double heatValue = cost == null ? null : cost.getHeatValue();
            gasHeatValues.put(m, heatValue != null && Double.isFinite(heatValue) && heatValue > 0
                    ? heatValue
                    : null);
        }
        List<String> gasWarnings = new ArrayList<>();
        Set<Integer> gasMonthsWithoutHeat = new TreeSet<>();
        List<GasMeter> gasMeters = gasMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();
        Set<String> unsupportedGasUnits = new TreeSet<>();
        Map<Integer, Map<Integer, MonthlyValue>> gasEnergyByMeter = new HashMap<>();
        for (GasMeter meter : gasMeters) {
            Map<Integer, MonthlyValue> byMonth = newMonthMap();
            for (GasReading reading : gasReadingRepository
                    .findByMeter_IdAndRecordedOnGreaterThanEqualAndRecordedOnLessThanOrderByRecordedOnAsc(
                            meter.getId(), yearFrom, yearTo)) {
                Double cubicMeters = gasToCubicMeters(reading.getValue(), meter.getUnit());
                if (cubicMeters == null) {
                    unsupportedGasUnits.add(meter.getUnit());
                    continue;
                }
                int m = reading.getRecordedOn().atZone(zone).getMonthValue();
                Double heatValue = gasHeatValues.get(m);
                if (heatValue == null) {
                    gasMonthsWithoutHeat.add(m);
                    heatValue = DEFAULT_GAS_HEAT_VALUE;
                }
                byMonth.get(m).add(cubicMeters * heatValue);
            }
            gasEnergyByMeter.put(meter.getId(), byMonth);
            for (int m = 1; m <= 12; m++) {
                gas.get(m).add(byMonth.get(m).value, byMonth.get(m).hasData);
            }
        }
        if (gasMeters.isEmpty()) {
            warnings.add("No active gas meters.");
            gasWarnings.add("No active gas meters.");
        }
        if (!unsupportedGasUnits.isEmpty()) {
            String message = "Gas units not converted to m3 and excluded: "
                    + String.join(", ", unsupportedGasUnits);
            warnings.add(message);
            gasWarnings.add(message);
        }
        if (!gasMonthsWithoutHeat.isEmpty()) {
            gasWarnings.add("Gas heat value is not set for month(s) "
                    + String.join(", ", gasMonthsWithoutHeat.stream().map(String::valueOf).toList())
                    + "; default 10 kWh/m3 used.");
        }

        Map<Integer, ProductionTotals> totalProduction = newMonthProductionMap();
        Map<Integer, Map<Integer, ProductionTotals>> productionByProduct = new HashMap<>();
        Map<Integer, Set<Integer>> legacyGroupProductIds = new HashMap<>();
        List<ProductionRecord> records = productionRecordRepository
                .findForCompanyBetween(companyId, yearFrom, yearTo);
        for (ProductionRecord record : records) {
            int m = record.getRecordedOn().atZone(zone).getMonthValue();
            String unit = normalizeUnit(record.getProduct().getUnit());
            totalProduction.get(m).add(record.getQuantity(), unit);
            int productId = record.getProduct().getId();
            productionByProduct
                    .computeIfAbsent(productId, id -> newMonthProductionMap())
                    .get(m)
                    .add(record.getQuantity(), unit);
            if (record.getProduct().getGroup() != null) {
                legacyGroupProductIds
                        .computeIfAbsent(record.getProduct().getGroup().getId(), id -> new LinkedHashSet<>())
                        .add(productId);
            }
        }
        if (records.isEmpty()) {
            warnings.add("No production records in " + effectiveYear + ".");
        } else if (productionIncomplete(totalProduction, effectiveMonth)) {
            warnings.add("Some production is not in kilograms or tons; only kg-equivalent production is used. See productionByUnit.");
        }

        Map<KpiCode, Map<Integer, Double>> mainTargets =
                targetService.effectiveTargets(companyId, effectiveYear);

        // Gas targets saved before the change are m3/kg. Convert them with the
        // same monthly heat value used for the actual, so target and actual
        // remain comparable in kWh/kg. New rows already store kWh/kg.
        Map<Integer, Double> gasTargets = mainTargets.get(KpiCode.GAS);
        if (gasTargets != null) {
            Map<Integer, String> gasTargetUnits =
                    targetService.effectiveUnits(companyId, effectiveYear, KpiCode.GAS);
            Map<Integer, Double> convertedGasTargets = new HashMap<>(gasTargets);
            for (int m = 1; m <= 12; m++) {
                Double target = convertedGasTargets.get(m);
                if (target == null || !isLegacyGasTargetUnit(gasTargetUnits.get(m))) {
                    continue;
                }
                Double heatValue = gasHeatValues.get(m);
                convertedGasTargets.put(
                        m,
                        target * (heatValue == null ? DEFAULT_GAS_HEAT_VALUE : heatValue));
            }
            mainTargets.put(KpiCode.GAS, convertedGasTargets);
        }

        KpiValueResponse waterKpi = buildValue(
                effectiveYear, effectiveMonth,
                KpiCode.WATER.name(), KpiCode.WATER.getDisplayName(),
                KpiCode.WATER.getUnit(), KpiCode.WATER.getEnergyUnit(),
                null, null, null, waterMeters.size(),
                water, totalProduction, mainTargets.get(KpiCode.WATER),
                new ArrayList<>());

        KpiValueResponse gasKpi = buildValue(
                effectiveYear, effectiveMonth,
                KpiCode.GAS.name(), KpiCode.GAS.getDisplayName(),
                KpiCode.GAS.getUnit(), KpiCode.GAS.getEnergyUnit(),
                null, null, null, gasMeters.size(),
                gas, totalProduction, mainTargets.get(KpiCode.GAS),
                gasWarnings);

        KpiValueResponse electricityKpi = buildValue(
                effectiveYear, effectiveMonth,
                KpiCode.ELECTRICITY.name(), KpiCode.ELECTRICITY.getDisplayName(),
                KpiCode.ELECTRICITY.getUnit(), KpiCode.ELECTRICITY.getEnergyUnit(),
                null, null, null, activeMeters.size(),
                totalElectric, totalProduction, mainTargets.get(KpiCode.ELECTRICITY),
                new ArrayList<>());

        List<KpiCategory> categories = kpiCategoryRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(category -> !Boolean.TRUE.equals(category.getArchived()))
                .filter(category -> !Boolean.TRUE.equals(category.getDeleted()))
                .toList();
        List<KpiCategory> electricCategories = categories.stream()
                .filter(this::isElectricCategory)
                .toList();
        List<KpiCategory> gasCategoryDefinitions = categories.stream()
                .filter(this::isGasCategory)
                .toList();

        Map<Long, List<ElectricMeter>> metersByCategory = new HashMap<>();
        Map<Integer, ElectricMeter> activeMetersById = new HashMap<>();
        for (ElectricMeter meter : activeMeters) activeMetersById.put(meter.getId(), meter);
        for (KpiCategoryMeter row : kpiCategoryMeterRepository
                .findAllByCategory_Company_Id(companyId)) {
            ElectricMeter meter = activeMetersById.get(row.getMeter().getId());
            if (meter != null) {
                metersByCategory
                        .computeIfAbsent(row.getCategory().getId(), id -> new ArrayList<>())
                        .add(meter);
            }
        }

        // Formula-enabled electric groups replace their own usual sum in KPI too.
        // A category uses that corrected energy only when its assigned active
        // meters exactly match the group's active membership (including children).
        List<GroupNode> electricGroupNodes = groupNodeRepository
                .findAllByCompany_IdAndModuleOrderByIdAsc(companyId, GroupModule.ELECTRIC);
        Map<Integer, List<GroupNode>> electricChildrenByParent = new HashMap<>();
        for (GroupNode node : electricGroupNodes) {
            if (node.getParent() != null) {
                electricChildrenByParent.computeIfAbsent(node.getParent().getId(), id -> new ArrayList<>())
                        .add(node);
            }
        }
        Map<Integer, Set<Integer>> electricMembersByGroup = new HashMap<>();
        for (GroupMember member : groupMemberRepository
                .findAllByGroup_Company_IdAndGroup_Module(companyId, GroupModule.ELECTRIC)) {
            electricMembersByGroup.computeIfAbsent(member.getGroup().getId(), id -> new LinkedHashSet<>())
                    .add(member.getMemberId());
        }
        List<FormulaGroup> formulaGroups = new ArrayList<>();
        for (GroupNode node : electricGroupNodes) {
            if (!Boolean.TRUE.equals(node.getEnergyCalculationEnabled())
                    || Boolean.TRUE.equals(node.getArchived())) continue;
            Set<Integer> members = memberIdsIncludingDescendants(
                    node.getId(), electricMembersByGroup, electricChildrenByParent);
            members.retainAll(activeMetersById.keySet());
            if (members.isEmpty()) continue;
            formulaGroups.add(new FormulaGroup(node, members,
                    formulaMonths(companyId, node, effectiveYear, zone)));
        }

        Map<Long, List<GasMeter>> gasMetersByCategory = new HashMap<>();
        Map<Integer, GasMeter> activeGasMetersById = new HashMap<>();
        for (GasMeter meter : gasMeters) activeGasMetersById.put(meter.getId(), meter);
        for (KpiCategoryGasMeter row : kpiCategoryGasMeterRepository
                .findAllByCategory_Company_Id(companyId)) {
            GasMeter meter = activeGasMetersById.get(row.getGasMeter().getId());
            if (meter != null) {
                gasMetersByCategory
                        .computeIfAbsent(row.getCategory().getId(), id -> new ArrayList<>())
                        .add(meter);
            }
        }

        Map<Long, List<GroupNode>> gasGroupsByCategory = new HashMap<>();
        for (KpiCategoryGasGroup row : kpiCategoryGasGroupRepository.findAllByCategory_Company_Id(companyId)) {
            if (!Boolean.TRUE.equals(row.getGasGroup().getArchived())) {
                gasGroupsByCategory.computeIfAbsent(row.getCategory().getId(), id -> new ArrayList<>())
                        .add(row.getGasGroup());
            }
        }
        Map<Integer, Set<Integer>> gasMembersByGroup = new HashMap<>();
        Set<Integer> explicitlyGroupedGasMeters = new HashSet<>();
        for (GroupMember member : groupMemberRepository
                .findAllByGroup_Company_IdAndGroup_Module(companyId, GroupModule.GAS)) {
            gasMembersByGroup.computeIfAbsent(member.getGroup().getId(), id -> new LinkedHashSet<>())
                    .add(member.getMemberId());
            explicitlyGroupedGasMeters.add(member.getMemberId());
        }
        // Same direct-member/legacy fallback rule as the Gas workspace. Child
        // groups are not rolled up, and each group's own coefficient is applied once.
        for (GroupNode group : groupNodeRepository
                .findAllByCompany_IdAndModuleOrderByIdAsc(companyId, GroupModule.GAS)) {
            Set<Integer> members = gasMembersByGroup.computeIfAbsent(group.getId(), id -> new LinkedHashSet<>());
            for (GasMeter meter : gasMeters) {
                if (!explicitlyGroupedGasMeters.contains(meter.getId()) && meter.getGroup() != null
                        && meter.getGroup().getName() != null && group.getName() != null
                        && meter.getGroup().getName().trim().equals(group.getName().trim())) {
                    members.add(meter.getId());
                }
            }
        }

        Map<Long, Set<Integer>> productionGroupsByCategory = new HashMap<>();
        Map<Long, Set<Integer>> categoryProductionProductIds = new HashMap<>();

        List<GroupNode> productionGroupNodes = groupNodeRepository
                .findAllByCompany_IdAndModuleOrderByIdAsc(companyId, GroupModule.PRODUCTION);
        Map<Integer, List<GroupNode>> productionChildrenByParent = new HashMap<>();
        for (GroupNode group : productionGroupNodes) {
            if (group.getParent() != null) {
                productionChildrenByParent
                        .computeIfAbsent(group.getParent().getId(), id -> new ArrayList<>())
                        .add(group);
            }
        }
        Map<Integer, Set<Integer>> productionMembersByGroup = new HashMap<>();
        for (GroupMember member : groupMemberRepository
                .findAllByGroup_Company_IdAndGroup_Module(companyId, GroupModule.PRODUCTION)) {
            productionMembersByGroup
                    .computeIfAbsent(member.getGroup().getId(), id -> new LinkedHashSet<>())
                    .add(member.getMemberId());
        }

        for (KpiCategoryProductionGroup row : kpiCategoryProductionGroupRepository
                .findAllByCategory_Company_Id(companyId)) {
            Long categoryId = row.getCategory().getId();
            var legacyGroup = row.getProductGroup();
            productionGroupsByCategory
                    .computeIfAbsent(categoryId, id -> new LinkedHashSet<>())
                    .add(legacyGroup.getId());

            // The production module manages membership in the shared PRODUCTION
            // group tree. Match the legacy group by name and include all its
            // members (and sub-group members) so the KPI uses the group sum.
            Set<Integer> productIds = categoryProductionProductIds
                    .computeIfAbsent(categoryId, id -> new LinkedHashSet<>());
            productIds.addAll(legacyGroupProductIds.getOrDefault(legacyGroup.getId(), Set.of()));
            for (GroupNode node : productionGroupNodes) {
                if (node.getName() != null
                        && node.getName().trim().equalsIgnoreCase(legacyGroup.getName().trim())) {
                    productIds.addAll(productionMemberIds(
                            node, productionMembersByGroup, productionChildrenByParent));
                }
            }
        }

        List<KpiValueResponse> categoryRows = new ArrayList<>();
        List<KpiValueResponse> meterRows = new ArrayList<>();
        for (KpiCategory category : electricCategories) {
            List<ElectricMeter> meters = metersByCategory.getOrDefault(category.getId(), List.of());
            FormulaGroup formulaGroup = matchFormulaGroup(formulaGroups, meters, category.getName());
            Map<Integer, MonthlyValue> categoryEnergy = formulaGroup != null
                    ? formulaGroup.months().energy()
                    : energyForMeters(meters, energyByMeter);
            Set<Integer> groupIds = productionGroupsByCategory.get(category.getId());
            Set<Integer> productIds = groupIds == null
                    ? null
                    : categoryProductionProductIds.getOrDefault(category.getId(), Set.of());
            Map<Integer, ProductionTotals> categoryProduction = productionForCategory(
                    productIds,
                    totalProduction,
                    productionByProduct);
            Map<Integer, Double> categoryTargets =
                    categoryTargetService.effectiveTargets(category.getId(), effectiveYear);

            List<String> categoryWarnings = new ArrayList<>();
            if (meters.isEmpty()) {
                categoryWarnings.add("No electric meters are assigned to this category.");
            }
            if (formulaGroup != null) {
                categoryWarnings.addAll(formulaWarnings(formulaGroup.group().getName(), formulaGroup.months()));
            }
            categoryRows.add(buildValue(
                    effectiveYear, effectiveMonth,
                    category.getCode(), category.getName(),
                    category.getUnit(), "kWh",
                    category.getId(), null, null, meters.size(),
                    categoryEnergy, categoryProduction, categoryTargets,
                    categoryWarnings));

            for (ElectricMeter meter : meters) {
                List<String> meterWarnings = new ArrayList<>();
                if (formulaGroup != null) {
                    meterWarnings.add("Category KPI uses the corrected group formula \"" + formulaGroup.group().getName()
                            + "\"; this per-meter row shows the meter's raw active import.");
                }
                meterRows.add(buildValue(
                        effectiveYear, effectiveMonth,
                        category.getCode(), meter.getName(),
                        category.getUnit(), "kWh",
                        category.getId(), meter.getId(), meter.getName(), 1,
                        energyByMeter.get(meter.getId()), categoryProduction, categoryTargets,
                        meterWarnings));
            }
        }

        List<KpiValueResponse> gasCategoryRows = new ArrayList<>();
        for (KpiCategory category : gasCategoryDefinitions) {
            List<GasMeter> meters = gasMetersByCategory.getOrDefault(category.getId(), List.of());
            GasCategoryEnergy source = gasCategoryEnergy(category, meters,
                    gasGroupsByCategory.getOrDefault(category.getId(), List.of()),
                    gasMembersByGroup, activeGasMetersById, gasEnergyByMeter);
            Set<Integer> groupIds = productionGroupsByCategory.get(category.getId());
            Set<Integer> productIds = groupIds == null
                    ? null
                    : categoryProductionProductIds.getOrDefault(category.getId(), Set.of());
            Map<Integer, ProductionTotals> categoryProduction = productionForCategory(
                    productIds,
                    totalProduction,
                    productionByProduct);
            Map<Integer, Double> categoryTargets =
                    categoryTargetService.effectiveTargets(category.getId(), effectiveYear);

            List<String> categoryWarnings = new ArrayList<>(source.warnings());
            categoryWarnings.addAll(gasWarnings);
            gasCategoryRows.add(buildValue(
                    effectiveYear, effectiveMonth,
                    category.getCode(), category.getName(),
                    category.getUnit(), "kWh",
                    category.getId(), null, null, source.meterCount(),
                    source.energy(), categoryProduction, categoryTargets,
                    categoryWarnings));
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
                .gasCategories(gasCategoryRows)
                .warnings(warnings)
                .build();
    }

    public List<KpiGroupResponse> getElectricGroupKpis(
            Integer companyId, Integer year, Integer month, Integer onlyGroupId) {
        int effectiveYear = requireYear(year);
        int effectiveMonth = requireMonth(month);
        ZoneId zone = ZoneId.systemDefault();
        Instant yearFrom = LocalDate.of(effectiveYear, 1, 1).atStartOfDay(zone).toInstant();
        Instant yearTo = LocalDate.of(effectiveYear + 1, 1, 1).atStartOfDay(zone).toInstant();

        List<GroupNode> allGroups = groupNodeRepository
                .findAllByCompany_IdAndModuleOrderByIdAsc(companyId, GroupModule.ELECTRIC);
        Map<Integer, List<GroupNode>> childrenByParent = new HashMap<>();
        for (GroupNode group : allGroups) {
            if (group.getParent() != null) {
                childrenByParent.computeIfAbsent(group.getParent().getId(), id -> new ArrayList<>())
                        .add(group);
            }
        }

        Map<Integer, Set<Integer>> membersByGroup = new HashMap<>();
        for (GroupMember member : groupMemberRepository
                .findAllByGroup_Company_IdAndGroup_Module(companyId, GroupModule.ELECTRIC)) {
            membersByGroup.computeIfAbsent(member.getGroup().getId(), id -> new LinkedHashSet<>())
                    .add(member.getMemberId());
        }

        List<ElectricMeter> activeMeters = electricMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();
        Map<Integer, ElectricMeter> meterById = new HashMap<>();
        Map<Integer, Map<Integer, MonthlyValue>> energyByMeter = new HashMap<>();
        for (ElectricMeter meter : activeMeters) {
            meterById.put(meter.getId(), meter);
            energyByMeter.put(meter.getId(), energyForMeter(meter, yearFrom, yearTo, zone));
        }
        Map<Integer, FormulaMonths> formulaByGroup = new HashMap<>();
        for (GroupNode node : allGroups) {
            if (Boolean.TRUE.equals(node.getEnergyCalculationEnabled())) {
                formulaByGroup.put(node.getId(), formulaMonths(companyId, node, effectiveYear, zone));
            }
        }

        Map<Integer, ProductionTotals> totalProduction = newMonthProductionMap();
        Map<Integer, Map<Integer, ProductionTotals>> productionByProduct = new HashMap<>();
        Map<Integer, Set<Integer>> legacyGroupProductIds = new HashMap<>();
        for (ProductionRecord record : productionRecordRepository
                .findForCompanyBetween(companyId, yearFrom, yearTo)) {
            int m = record.getRecordedOn().atZone(zone).getMonthValue();
            String unit = normalizeUnit(record.getProduct().getUnit());
            totalProduction.get(m).add(record.getQuantity(), unit);
            int productId = record.getProduct().getId();
            productionByProduct
                    .computeIfAbsent(productId, id -> newMonthProductionMap())
                    .get(m)
                    .add(record.getQuantity(), unit);
            if (record.getProduct().getGroup() != null) {
                legacyGroupProductIds
                        .computeIfAbsent(record.getProduct().getGroup().getId(), id -> new LinkedHashSet<>())
                        .add(productId);
            }
        }

        List<KpiCategory> categories = kpiCategoryRepository
                .findAllByCompany_IdAndArchivedFalseOrderByIdAsc(companyId).stream()
                .filter(category -> !Boolean.TRUE.equals(category.getDeleted()))
                .filter(category -> category.getKind() == null
                        || "ELECTRICITY".equalsIgnoreCase(category.getKind()))
                .toList();
        Map<Long, List<ElectricMeter>> metersByCategory = new HashMap<>();
        for (KpiCategoryMeter row : kpiCategoryMeterRepository
                .findAllByCategory_Company_Id(companyId)) {
            ElectricMeter meter = meterById.get(row.getMeter().getId());
            if (meter != null) {
                metersByCategory.computeIfAbsent(row.getCategory().getId(), id -> new ArrayList<>())
                        .add(meter);
            }
        }
        Map<Long, Set<Integer>> productionGroupsByCategory = new HashMap<>();
        Map<Long, Set<Integer>> categoryProductionProductIds = new HashMap<>();

        List<GroupNode> productionGroupNodes = groupNodeRepository
                .findAllByCompany_IdAndModuleOrderByIdAsc(companyId, GroupModule.PRODUCTION);
        Map<Integer, List<GroupNode>> productionChildrenByParent = new HashMap<>();
        for (GroupNode group : productionGroupNodes) {
            if (group.getParent() != null) {
                productionChildrenByParent
                        .computeIfAbsent(group.getParent().getId(), id -> new ArrayList<>())
                        .add(group);
            }
        }
        Map<Integer, Set<Integer>> productionMembersByGroup = new HashMap<>();
        for (GroupMember member : groupMemberRepository
                .findAllByGroup_Company_IdAndGroup_Module(companyId, GroupModule.PRODUCTION)) {
            productionMembersByGroup
                    .computeIfAbsent(member.getGroup().getId(), id -> new LinkedHashSet<>())
                    .add(member.getMemberId());
        }

        for (KpiCategoryProductionGroup row : kpiCategoryProductionGroupRepository
                .findAllByCategory_Company_Id(companyId)) {
            Long categoryId = row.getCategory().getId();
            var legacyGroup = row.getProductGroup();
            productionGroupsByCategory
                    .computeIfAbsent(categoryId, id -> new LinkedHashSet<>())
                    .add(legacyGroup.getId());

            // The production module manages membership in the shared PRODUCTION
            // group tree. Match the legacy group by name and include all its
            // members (and sub-group members) so the KPI uses the group sum.
            Set<Integer> productIds = categoryProductionProductIds
                    .computeIfAbsent(categoryId, id -> new LinkedHashSet<>());
            productIds.addAll(legacyGroupProductIds.getOrDefault(legacyGroup.getId(), Set.of()));
            for (GroupNode node : productionGroupNodes) {
                if (node.getName() != null
                        && node.getName().trim().equalsIgnoreCase(legacyGroup.getName().trim())) {
                    productIds.addAll(productionMemberIds(
                            node, productionMembersByGroup, productionChildrenByParent));
                }
            }
        }

        Map<Long, Map<Integer, Double>> categoryTargets = new HashMap<>();
        for (KpiCategory category : categories) {
            categoryTargets.put(category.getId(),
                    categoryTargetService.effectiveTargets(category.getId(), effectiveYear));
        }

        List<GroupNode> selected = onlyGroupId == null
                ? allGroups.stream()
                        .filter(group -> !Boolean.TRUE.equals(group.getArchived()))
                        .sorted((a, b) -> a.getId().compareTo(b.getId()))
                        .toList()
                : allGroups.stream().filter(group -> group.getId().equals(onlyGroupId)).toList();

        List<KpiGroupResponse> result = new ArrayList<>(selected.size());
        for (GroupNode group : selected) {
            result.add(buildGroupKpi(
                    group,
                    effectiveYear,
                    effectiveMonth,
                    membersByGroup,
                    childrenByParent,
                    meterById,
                    energyByMeter,
                    totalProduction,
                    productionByProduct,
                    categoryProductionProductIds,
                    categories,
                    metersByCategory,
                    productionGroupsByCategory,
                    categoryTargets,
                    formulaByGroup));
        }
        return result;
    }

    private KpiGroupResponse buildGroupKpi(
            GroupNode group,
            int year,
            int month,
            Map<Integer, Set<Integer>> membersByGroup,
            Map<Integer, List<GroupNode>> childrenByParent,
            Map<Integer, ElectricMeter> meterById,
            Map<Integer, Map<Integer, MonthlyValue>> energyByMeter,
            Map<Integer, ProductionTotals> totalProduction,
            Map<Integer, Map<Integer, ProductionTotals>> productionByProduct,
            Map<Long, Set<Integer>> categoryProductionProductIds,
            List<KpiCategory> categories,
            Map<Long, List<ElectricMeter>> metersByCategory,
            Map<Long, Set<Integer>> productionGroupsByCategory,
            Map<Long, Map<Integer, Double>> categoryTargets,
            Map<Integer, FormulaMonths> formulaByGroup) {
        Set<Integer> memberIds = memberIdsIncludingDescendants(
                group.getId(), membersByGroup, childrenByParent);
        FormulaMonths ownFormula = formulaByGroup.get(group.getId());
        Map<Integer, MonthlyValue> groupEnergy = groupEnergyForKpi(
                group, memberIds, membersByGroup, childrenByParent, energyByMeter, formulaByGroup);
        double totalEnergyKwh = sumMonths(groupEnergy, month);

        List<GroupNode> formulaChildren = new ArrayList<>();
        if (ownFormula == null) {
            collectTopFormulaGroupsBelow(group.getId(), childrenByParent, formulaByGroup, formulaChildren);
        }
        List<String> groupWarnings = new ArrayList<>();
        if (ownFormula != null) {
            groupWarnings.addAll(formulaWarnings(group.getName(), ownFormula));
        } else {
            for (GroupNode child : formulaChildren) {
                groupWarnings.addAll(formulaWarnings(child.getName(), formulaByGroup.get(child.getId())));
            }
        }

        Set<Integer> activeMemberIds = new HashSet<>(memberIds);
        activeMemberIds.retainAll(meterById.keySet());
        List<KpiValueResponse> categoryRows = new ArrayList<>();
        for (KpiCategory category : categories) {
            List<ElectricMeter> assigned = metersByCategory
                    .getOrDefault(category.getId(), List.of()).stream()
                    .filter(meter -> memberIds.contains(meter.getId()))
                    .toList();
            if (assigned.isEmpty()) continue;

            Set<Integer> assignedIds = new HashSet<>();
            for (ElectricMeter meter : assigned) assignedIds.add(meter.getId());
            boolean useGroupFormula = ownFormula != null && !assignedIds.isEmpty()
                    && assignedIds.equals(activeMemberIds);
            Map<Integer, MonthlyValue> categoryEnergy = useGroupFormula
                    ? ownFormula.energy()
                    : energyForMeters(assigned, energyByMeter);
            Set<Integer> groupIds = productionGroupsByCategory.get(category.getId());
            Set<Integer> productIds = groupIds == null
                    ? null
                    : categoryProductionProductIds.getOrDefault(category.getId(), Set.of());
            Map<Integer, ProductionTotals> categoryProduction = productionForCategory(
                    productIds,
                    totalProduction,
                    productionByProduct);
            List<String> categoryWarnings = new ArrayList<>();
            if (useGroupFormula) {
                categoryWarnings.addAll(formulaWarnings(group.getName(), ownFormula));
            }
            categoryRows.add(buildValue(
                    year, month,
                    category.getCode(), category.getName(),
                    category.getUnit(), "kWh",
                    category.getId(), null, null, assigned.size(),
                    categoryEnergy, categoryProduction,
                    categoryTargets.getOrDefault(category.getId(), Map.of()),
                    categoryWarnings));
        }

        KpiGroupResponse.KpiGroupResponseBuilder builder = KpiGroupResponse.builder()
                .groupId(group.getId())
                .groupName(group.getName())
                .memberCount(memberIds.size())
                .totalEnergyKwh(round(totalEnergyKwh, 3))
                .totalProductionKg(round(sumProduction(totalProduction, month), 3))
                .categories(categoryRows)
                .warnings(groupWarnings);

        if (categoryRows.size() == 1) {
            KpiValueResponse row = categoryRows.get(0);
            builder.actual(row.getMonth().getActual())
                    .target(row.getMonth().getTarget())
                    .deviation(row.getMonth().getDeviation())
                    .deviationPercent(row.getMonth().getDeviationPercent())
                    .status(row.getMonth().getStatus())
                    .unit(row.getUnit());
        } else {
            builder.status(categoryRows.isEmpty() ? "NO_CATEGORIES" : "MIXED_CATEGORIES");
        }
        return builder.build();
    }

    // ── value assembly ───────────────────────────────────────────────────────

    private KpiValueResponse buildValue(
            int year,
            int selectedMonth,
            String code,
            String name,
            String unit,
            String energyUnit,
            Long categoryId,
            Integer meterId,
            String meterName,
            Integer meterCount,
            Map<Integer, MonthlyValue> energyByMonth,
            Map<Integer, ProductionTotals> productionByMonth,
            Map<Integer, Double> monthTargets,
            List<String> extraWarnings) {
        List<KpiMonthlyResponse> monthly = new ArrayList<>(12);
        for (int month = 1; month <= 12; month++) {
            monthly.add(KpiMonthlyResponse.builder()
                    .month(month)
                    .value(periodValue(
                            energyByMonth.get(month),
                            productionByMonth.get(month),
                            monthTargets == null ? null : monthTargets.get(month),
                            energyUnit))
                    .build());
        }

        KpiPeriodValueResponse monthValue = monthly.get(selectedMonth - 1).getValue();
        KpiPeriodValueResponse ytdValue = buildYtd(
                selectedMonth, energyByMonth, productionByMonth, monthTargets, energyUnit);

        List<String> warnings = new ArrayList<>(extraWarnings);
        if (!hasData(energyByMonth, selectedMonth)) {
            warnings.add("No energy readings in the selected period.");
        }
        if (productionIncomplete(productionByMonth, selectedMonth)) {
            warnings.add("Some production is not in kilograms or tons; only kg-equivalent production is used.");
        }

        return KpiValueResponse.builder()
                .code(code)
                .name(meterName != null ? meterName : name)
                .categoryId(categoryId)
                .meterId(meterId)
                .meterName(meterName)
                .meterCount(meterCount)
                .unit(unit)
                .month(monthValue)
                .ytd(ytdValue)
                .monthly(monthly)
                .warnings(warnings)
                .build();
    }

    private KpiPeriodValueResponse buildYtd(
            int selectedMonth,
            Map<Integer, MonthlyValue> energyByMonth,
            Map<Integer, ProductionTotals> productionByMonth,
            Map<Integer, Double> targets,
            String energyUnit) {
        MonthlyValue ytdEnergy = new MonthlyValue();
        ProductionTotals ytdProduction = new ProductionTotals();
        for (int month = 1; month <= selectedMonth; month++) {
            ytdEnergy.add(energyByMonth.get(month).value, energyByMonth.get(month).hasData);
            ytdProduction.mergeFrom(productionByMonth.get(month));
        }
        Double target = weightedTarget(selectedMonth, productionByMonth, targets);
        return periodValue(ytdEnergy, ytdProduction, target, energyUnit);
    }

    private KpiPeriodValueResponse periodValue(
            MonthlyValue energy,
            ProductionTotals production,
            Double target,
            String energyUnit) {
        double productionKg = production == null ? 0.0 : production.kg;
        boolean productionComplete = production == null || production.complete;
        Double actual = null;
        Double deviation = null;
        Double deviationPercent = null;
        String status;

        if (!energy.hasData) {
            status = "NO_DATA";
        } else if (productionKg <= 0) {
            status = "NO_PRODUCTION";
        } else {
            // kg-equivalent production exists, so the intensity can be
            // calculated even when some production is logged in other units.
            // The INCOMPLETE_PRODUCTION status keeps the data-quality warning
            // visible without hiding the actual value.
            actual = round(energy.value / productionKg, 6);
            if (target != null) {
                deviation = round((actual - target) / target, 6);
                deviationPercent = round(deviation * 100.0, 2);
            }
            if (!productionComplete) {
                status = "INCOMPLETE_PRODUCTION";
            } else if (target == null) {
                status = "NO_TARGET";
            } else if (deviation < 0) {
                status = "UNDER_TARGET";
            } else if (deviation > 0) {
                status = "OVER_TARGET";
            } else {
                status = "ON_TARGET";
            }
        }

        return KpiPeriodValueResponse.builder()
                .energy(round(energy.value, 3))
                .energyUnit(energyUnit)
                .productionKg(round(productionKg, 3))
                .productionByUnit(production == null ? Map.of() : new TreeMap<>(production.byUnit))
                .productionComplete(productionComplete)
                .actual(actual)
                .target(target)
                .deviation(deviation)
                .deviationPercent(deviationPercent)
                .status(status)
                .build();
    }

    // ── data helpers ─────────────────────────────────────────────────────────

    private record FormulaMonths(Map<Integer, MonthlyValue> energy,
                                 Set<Integer> incompleteMonths,
                                 Set<Integer> negativeMonths) {}

    private record FormulaGroup(GroupNode group, Set<Integer> memberIds, FormulaMonths months) {}

    /** Formula energy per calendar month, using the same calculation as the group view. */
    private FormulaMonths formulaMonths(Integer companyId, GroupNode group, int year, ZoneId zone) {
        Map<Integer, MonthlyValue> energy = newMonthMap();
        Set<Integer> incomplete = new TreeSet<>();
        Set<Integer> negative = new TreeSet<>();
        for (int m = 1; m <= 12; m++) {
            LocalDate from = LocalDate.of(year, m, 1);
            var result = groupEnergyCalculationService.calculate(
                    companyId, group.getId(), from, from.plusMonths(1), zone.getId());
            if (result.totalKwh() == null || !Double.isFinite(result.totalKwh())) continue;
            energy.get(m).add(result.totalKwh());
            if (result.totalKwh() < 0) negative.add(m);
            if (!"COMPLETE".equals(result.status())) incomplete.add(m);
        }
        return new FormulaMonths(energy, incomplete, negative);
    }

    private List<String> formulaWarnings(String groupName, FormulaMonths formula) {
        List<String> warnings = new ArrayList<>();
        warnings.add("Energy uses the corrected formula from group \"" + groupName + "\".");
        if (!formula.incompleteMonths().isEmpty()) {
            warnings.add("Corrected group energy uses partial data in month(s) "
                    + String.join(", ", formula.incompleteMonths().stream().sorted()
                            .map(String::valueOf).toList())
                    + " because not every day has data; missing days are not zero.");
        }
        if (!formula.negativeMonths().isEmpty()) {
            warnings.add("Corrected group energy is negative in month(s) "
                    + String.join(", ", formula.negativeMonths().stream().sorted()
                            .map(String::valueOf).toList())
                    + "; check the group formula and meter counters.");
        }
        return warnings;
    }

    private Set<Integer> memberIdsIncludingDescendants(
            Integer groupId,
            Map<Integer, Set<Integer>> membersByGroup,
            Map<Integer, List<GroupNode>> childrenByParent) {
        Set<Integer> memberIds = new LinkedHashSet<>(membersByGroup.getOrDefault(groupId, Set.of()));
        Set<Integer> visited = new HashSet<>();
        ArrayList<Integer> queue = new ArrayList<>();
        for (GroupNode child : childrenByParent.getOrDefault(groupId, List.of())) {
            queue.add(child.getId());
        }
        while (!queue.isEmpty()) {
            Integer childId = queue.remove(queue.size() - 1);
            if (!visited.add(childId)) continue;
            memberIds.addAll(membersByGroup.getOrDefault(childId, Set.of()));
            for (GroupNode child : childrenByParent.getOrDefault(childId, List.of())) {
                queue.add(child.getId());
            }
        }
        return memberIds;
    }

    /** Formula-enabled groups in the subtree, without descending into an enabled group. */
    private void collectTopFormulaGroupsBelow(
            Integer parentId,
            Map<Integer, List<GroupNode>> childrenByParent,
            Map<Integer, FormulaMonths> formulaByGroup,
            List<GroupNode> result) {
        for (GroupNode child : childrenByParent.getOrDefault(parentId, List.of())) {
            if (formulaByGroup.containsKey(child.getId())) {
                result.add(child);
            } else {
                collectTopFormulaGroupsBelow(child.getId(), childrenByParent, formulaByGroup, result);
            }
        }
    }

    /** Parent groups include a formula-enabled child instead of its raw member meters. */
    private Map<Integer, MonthlyValue> groupEnergyForKpi(
            GroupNode group,
            Set<Integer> memberIds,
            Map<Integer, Set<Integer>> membersByGroup,
            Map<Integer, List<GroupNode>> childrenByParent,
            Map<Integer, Map<Integer, MonthlyValue>> energyByMeter,
            Map<Integer, FormulaMonths> formulaByGroup) {
        FormulaMonths own = formulaByGroup.get(group.getId());
        if (own != null) return own.energy();

        List<GroupNode> formulaChildren = new ArrayList<>();
        collectTopFormulaGroupsBelow(group.getId(), childrenByParent, formulaByGroup, formulaChildren);
        Set<Integer> excludedMeterIds = new HashSet<>();
        for (GroupNode child : formulaChildren) {
            excludedMeterIds.addAll(memberIdsIncludingDescendants(
                    child.getId(), membersByGroup, childrenByParent));
        }
        Map<Integer, MonthlyValue> result = newMonthMap();
        for (Integer meterId : memberIds) {
            if (excludedMeterIds.contains(meterId)) continue;
            Map<Integer, MonthlyValue> energy = energyByMeter.get(meterId);
            if (energy == null) continue;
            for (int m = 1; m <= 12; m++) {
                result.get(m).add(energy.get(m).value, energy.get(m).hasData);
            }
        }
        for (GroupNode child : formulaChildren) {
            FormulaMonths formula = formulaByGroup.get(child.getId());
            for (int m = 1; m <= 12; m++) {
                MonthlyValue value = formula.energy().get(m);
                result.get(m).add(value.value, value.hasData);
            }
        }
        return result;
    }

    /** Match an electric KPI category to a corrected group with the same active meters. */
    private FormulaGroup matchFormulaGroup(
            List<FormulaGroup> formulaGroups, List<ElectricMeter> meters, String categoryName) {
        if (meters.isEmpty() || formulaGroups.isEmpty()) return null;
        Set<Integer> meterIds = new HashSet<>();
        for (ElectricMeter meter : meters) meterIds.add(meter.getId());
        List<FormulaGroup> matches = new ArrayList<>();
        for (FormulaGroup formulaGroup : formulaGroups) {
            if (formulaGroup.memberIds().equals(meterIds)) matches.add(formulaGroup);
        }
        if (matches.size() <= 1) return matches.isEmpty() ? null : matches.get(0);
        String normalized = categoryName == null ? "" : categoryName.trim().toLowerCase(Locale.ROOT);
        FormulaGroup named = null;
        for (FormulaGroup formulaGroup : matches) {
            String groupName = formulaGroup.group().getName();
            if (groupName != null && groupName.trim().toLowerCase(Locale.ROOT).equals(normalized)) {
                if (named != null) return null;
                named = formulaGroup;
            }
        }
        return named;
    }

    private Map<Integer, MonthlyValue> energyForMeter(
            ElectricMeter meter, Instant from, Instant to, ZoneId zone) {
        Map<Integer, MonthlyValue> byMonth = newMonthMap();
        List<ElectricMeterEnergyReading> readings = electricReadingRepository
                .findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThanOrderByCreatedOnAsc(
                        meter.getId(), from, to);
        Map<Long, ElectricMeterEnergyUsageData> usageByReading = usageService.ensureFor(readings);
        for (ElectricMeterEnergyReading reading : readings) {
            ElectricMeterEnergyUsageData usage = usageByReading.get(reading.getId());
            if (usage == null) continue;
            var response = usageService.toResponse(usage);
            double kwh = (response.getTotalActiveEnergyImportTariff1()
                    + response.getTotalActiveEnergyImportTariff2()) / KWH_DIVISOR;
            int m = reading.getCreatedOn().atZone(zone).getMonthValue();
            byMonth.get(m).add(kwh);
        }
        return byMonth;
    }

    private Map<Integer, MonthlyValue> energyForMeters(
            List<ElectricMeter> meters,
            Map<Integer, Map<Integer, MonthlyValue>> energyByMeter) {
        Map<Integer, MonthlyValue> result = newMonthMap();
        for (ElectricMeter meter : meters) {
            Map<Integer, MonthlyValue> energy = energyByMeter.get(meter.getId());
            if (energy == null) continue;
            for (int m = 1; m <= 12; m++) {
                result.get(m).add(energy.get(m).value, energy.get(m).hasData);
            }
        }
        return result;
    }

    private Map<Integer, MonthlyValue> energyForGasMeters(
            List<GasMeter> meters,
            Map<Integer, Map<Integer, MonthlyValue>> energyByMeter) {
        Map<Integer, MonthlyValue> result = newMonthMap();
        for (GasMeter meter : meters) {
            Map<Integer, MonthlyValue> energy = energyByMeter.get(meter.getId());
            if (energy == null) continue;
            for (int m = 1; m <= 12; m++) {
                result.get(m).add(energy.get(m).value, energy.get(m).hasData);
            }
        }
        return result;
    }

    private record GasCategoryEnergy(Map<Integer, MonthlyValue> energy, int meterCount, List<String> warnings) {}

    private GasCategoryEnergy gasCategoryEnergy(
            KpiCategory category, List<GasMeter> meters, List<GroupNode> groups,
            Map<Integer, Set<Integer>> membersByGroup, Map<Integer, GasMeter> activeMeters,
            Map<Integer, Map<Integer, MonthlyValue>> energyByMeter) {
        String source = category.getGasSource() == null ? "METERS" : category.getGasSource();
        List<String> warnings = new ArrayList<>();
        if ("GROUPS".equals(source)) {
            Map<Integer, MonthlyValue> result = newMonthMap();
            Set<Integer> meterIds = new HashSet<>();
            if (groups.isEmpty()) warnings.add("No active gas groups are assigned to this category.");
            for (GroupNode group : groups) {
                List<GasMeter> members = membersByGroup.getOrDefault(group.getId(), Set.of()).stream()
                        .filter(activeMeters::containsKey).map(activeMeters::get).toList();
                members.forEach(meter -> meterIds.add(meter.getId()));
                double coefficient = group.getGasCoefficient() == null ? 1 : group.getGasCoefficient();
                if (!Double.isFinite(coefficient) || coefficient <= 0) {
                    warnings.add("Invalid coefficient for gas group " + group.getName() + "; excluded.");
                    continue;
                }
                Map<Integer, MonthlyValue> groupEnergy = energyForGasMeters(members, energyByMeter);
                for (int m = 1; m <= 12; m++) {
                    result.get(m).add(groupEnergy.get(m).value * coefficient, groupEnergy.get(m).hasData);
                }
            }
            if (meterIds.isEmpty()) warnings.add("The selected gas groups have no active meters.");
            return new GasCategoryEnergy(result, meterIds.size(), warnings);
        }
        if ("COEFFICIENT".equals(source)) {
            Double coefficient = category.getGasCoefficient();
            if (meters.size() != 1 || coefficient == null || !Double.isFinite(coefficient) || coefficient <= 0) {
                warnings.add("A positive coefficient and one active reference gas meter are required.");
                return new GasCategoryEnergy(newMonthMap(), meters.size(), warnings);
            }
            Map<Integer, MonthlyValue> result = energyForGasMeters(meters, energyByMeter);
            for (MonthlyValue value : result.values()) value.value *= coefficient;
            return new GasCategoryEnergy(result, 1, warnings);
        }
        if (meters.isEmpty()) warnings.add("No gas meters are assigned to this category.");
        return new GasCategoryEnergy(energyForGasMeters(meters, energyByMeter), meters.size(), warnings);
    }

    private boolean isElectricCategory(KpiCategory category) {
        return category.getKind() == null
                || "ELECTRICITY".equalsIgnoreCase(category.getKind());
    }

    private boolean isGasCategory(KpiCategory category) {
        return "GAS".equalsIgnoreCase(category.getKind());
    }

    /** All product IDs in a production group, including its sub-groups. */
    private Set<Integer> productionMemberIds(
            GroupNode group,
            Map<Integer, Set<Integer>> membersByGroup,
            Map<Integer, List<GroupNode>> childrenByParent) {
        Set<Integer> result = new LinkedHashSet<>(
                membersByGroup.getOrDefault(group.getId(), Set.of()));
        Set<Integer> visited = new HashSet<>();
        ArrayList<Integer> queue = new ArrayList<>();
        for (GroupNode child : childrenByParent.getOrDefault(group.getId(), List.of())) {
            queue.add(child.getId());
        }
        while (!queue.isEmpty()) {
            Integer childId = queue.remove(queue.size() - 1);
            if (!visited.add(childId)) continue;
            result.addAll(membersByGroup.getOrDefault(childId, Set.of()));
            for (GroupNode child : childrenByParent.getOrDefault(childId, List.of())) {
                queue.add(child.getId());
            }
        }
        return result;
    }

    private Map<Integer, ProductionTotals> productionForCategory(
            Set<Integer> productIds,
            Map<Integer, ProductionTotals> total,
            Map<Integer, Map<Integer, ProductionTotals>> byProduct) {
        // null means the category has no production groups -> total production.
        // An empty set means groups are selected but none resolve to products.
        if (productIds == null) {
            return total;
        }
        Map<Integer, ProductionTotals> result = newMonthProductionMap();
        for (int m = 1; m <= 12; m++) {
            for (Integer productId : productIds) {
                Map<Integer, ProductionTotals> productMonths = byProduct.get(productId);
                if (productMonths != null) {
                    result.get(m).mergeFrom(productMonths.get(m));
                }
            }
        }
        return result;
    }

    private Double weightedTarget(
            int selectedMonth,
            Map<Integer, ProductionTotals> productionByMonth,
            Map<Integer, Double> targets) {
        if (targets == null) return null;
        double weighted = 0.0;
        double weight = 0.0;
        double sum = 0.0;
        int count = 0;
        for (int month = 1; month <= selectedMonth; month++) {
            Double target = targets.get(month);
            if (target == null) continue;
            sum += target;
            count++;
            double production = productionByMonth.get(month).kg;
            if (production > 0) {
                weighted += target * production;
                weight += production;
            }
        }
        if (count == 0) return null;
        return weight > 0 ? round(weighted / weight, 6) : round(sum / count, 6);
    }

    private boolean productionIncomplete(
            Map<Integer, ProductionTotals> productionByMonth, int selectedMonth) {
        for (int month = 1; month <= selectedMonth; month++) {
            if (!productionByMonth.get(month).complete) return true;
        }
        return false;
    }

    private double sumProduction(Map<Integer, ProductionTotals> production, int lastMonth) {
        double total = 0.0;
        for (int m = 1; m <= lastMonth; m++) {
            total += production.get(m).kg;
        }
        return total;
    }

    private Map<Integer, MonthlyValue> newMonthMap() {
        Map<Integer, MonthlyValue> result = new LinkedHashMap<>();
        for (int m = 1; m <= 12; m++) result.put(m, new MonthlyValue());
        return result;
    }

    private Map<Integer, ProductionTotals> newMonthProductionMap() {
        Map<Integer, ProductionTotals> result = new LinkedHashMap<>();
        for (int m = 1; m <= 12; m++) result.put(m, new ProductionTotals());
        return result;
    }

    private boolean hasData(Map<Integer, MonthlyValue> values, int lastMonth) {
        for (int m = 1; m <= lastMonth; m++) {
            if (values.get(m).hasData) return true;
        }
        return false;
    }

    private double sumMonths(Map<Integer, MonthlyValue> values, int lastMonth) {
        double total = 0.0;
        for (int m = 1; m <= lastMonth; m++) total += values.get(m).value;
        return total;
    }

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
            default -> null;
        };
    }

    /** A gas target stored before the kWh/kg switch. */
    private boolean isLegacyGasTargetUnit(String unit) {
        if (unit == null || unit.isBlank()) return true;
        String normalized = unit.trim().toLowerCase(Locale.ROOT)
                .replace("³", "3")
                .replace(" ", "");
        return "m3/kg".equals(normalized);
    }

    private String normalizeUnit(String unit) {
        return unit == null
                ? "unknown"
                : unit.trim().toLowerCase(Locale.ROOT)
                        .replace(' ', '_')
                        .replace('-', '_');
    }

    private Double kg(double quantity, String unit) {
        return switch (unit) {
            case "kilograms", "kilogram", "kg", "kgs" -> quantity;
            case "tons", "ton", "tonnes", "tonne", "t" -> quantity * KG_PER_TON;
            default -> null;
        };
    }

    private int requireYear(Integer year) {
        int value = year == null ? LocalDate.now().getYear() : year;
        if (value < 2000 || value > 2100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Year must be between 2000 and 2100");
        }
        return value;
    }

    private int requireMonth(Integer month) {
        int value = month == null ? LocalDate.now().getMonthValue() : month;
        if (value < 1 || value > 12) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Month must be between 1 and 12");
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

        void add(double amount, boolean data) {
            value += amount;
            hasData |= data;
        }
    }

    private class ProductionTotals {
        private double kg;
        private boolean complete = true;
        private final Map<String, Double> byUnit = new TreeMap<>();

        void add(double quantity, String unit) {
            byUnit.merge(unit, quantity, Double::sum);
            Double kgValue = kg(quantity, unit);
            if (kgValue == null) {
                complete = false;
            } else {
                kg += kgValue;
            }
        }

        void mergeFrom(ProductionTotals other) {
            if (other == null) return;
            kg += other.kg;
            complete &= other.complete;
            other.byUnit.forEach((unit, value) -> byUnit.merge(unit, value, Double::sum));
        }
    }
}
