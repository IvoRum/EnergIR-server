package com.example.energier.server.service;

import com.example.energier.server.model.KpiCode;
import com.example.energier.server.model.request.CompressorKpiCategoryRequest;
import com.example.energier.server.model.request.CompressorKpiMeterRequest;
import com.example.energier.server.model.responce.CompressorKpiPeriodResponse;
import com.example.energier.server.model.responce.CompressorKpiResponse;
import com.example.energier.server.model.responce.CompressorKpiValueResponse;
import com.example.energier.server.model.responce.KpiCategoryResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.Compressor;
import com.example.energier.server.persistence.CompressorReading;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.persistence.ElectricMeterEnergyUsageData;
import com.example.energier.server.persistence.KpiCategory;
import com.example.energier.server.persistence.KpiCategoryCompressor;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.CompressorReadingRepository;
import com.example.energier.server.repository.CompressorRepository;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.repository.KpiCategoryCompressorRepository;
import com.example.energier.server.repository.KpiCategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Compressed-air KPIs in the Compressors workspace. The KPI and target are
 * the selected electric meter's kWh / air m3 for the same period. It is never
 * mixed with the electricity kWh/kg KPI or its target.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class CompressorKpiService {

    private static final String KIND = "COMPRESSED_AIR";
    private static final String UNIT = "kWh/m3";
    private static final double KWH_DIVISOR = 1000.0;

    private final CompanyRepository companyRepository;
    private final KpiCategoryRepository categoryRepository;
    private final KpiCategoryCompressorRepository categoryCompressorRepository;
    private final CompressorRepository compressorRepository;
    private final CompressorReadingRepository readingRepository;
    private final ElectricMeterRepository electricMeterRepository;
    private final ElectricMeterEnergyReadingRepository electricReadingRepository;
    private final ElectricMeterEnergyUsageService usageService;
    private final KpiTargetService targetService;
    private final KpiCategoryTargetService categoryTargetService;

    public CompressorKpiResponse getKpis(Integer companyId, Integer year, Integer month) {
        int effectiveYear = year == null ? LocalDate.now().getYear() : year;
        int effectiveMonth = month == null ? LocalDate.now().getMonthValue() : month;
        if (effectiveMonth < 1 || effectiveMonth > 12) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Month must be between 1 and 12");
        }
        ZoneId zone = ZoneId.systemDefault();
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));

        List<ElectricMeter> activeMeters = electricMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(meter -> !Boolean.TRUE.equals(meter.getArchived()))
                .toList();
        ElectricMeter mainMeter = activeMeters.stream()
                .filter(meter -> Boolean.TRUE.equals(meter.getMain()))
                .findFirst()
                .orElse(null);
        Map<Integer, EnergyMonths> energyByMeter = energyForMeters(activeMeters, effectiveYear, zone);

        Map<Integer, Compressor> compressors = new LinkedHashMap<>();
        for (Compressor compressor : compressorRepository.findAllByCompany_IdOrderByIdAsc(companyId)) {
            compressors.put(compressor.getId(), compressor);
        }

        Map<Integer, AirMonths> air = new HashMap<>();
        for (CompressorReading reading : readingRepository.findForCompanyBetween(
                companyId,
                LocalDate.of(effectiveYear, 1, 1).atStartOfDay(zone).toInstant(),
                LocalDate.of(effectiveYear + 1, 1, 1).atStartOfDay(zone).toInstant())) {
            Compressor compressor = compressors.get(reading.getCompressor().getId());
            if (compressor == null || Boolean.TRUE.equals(compressor.getArchived())) continue;
            double quantity = reading.getQuantity();
            if (!Double.isFinite(quantity)) continue;
            air.computeIfAbsent(compressor.getId(), id -> new AirMonths())
                    .add(reading.getRecordedOn().atZone(zone).getMonthValue(), quantity);
        }

        Map<Integer, Double> targets = targetService.effectiveTargets(companyId, effectiveYear)
                .getOrDefault(KpiCode.COMPRESSED_AIR, Map.of());

        Set<Integer> activeIds = new LinkedHashSet<>();
        for (Compressor compressor : compressors.values()) {
            if (!Boolean.TRUE.equals(compressor.getArchived())) activeIds.add(compressor.getId());
        }

        List<CompressorKpiValueResponse> categories = new ArrayList<>();
        for (KpiCategory category : categoryRepository.findAllByCompany_IdOrderByIdAsc(companyId)) {
            if (!KIND.equals(kind(category)) || Boolean.TRUE.equals(category.getArchived())) continue;
            List<Integer> selected = categoryCompressorRepository.findAllByCategory_IdOrderByIdAsc(category.getId())
                    .stream().map(link -> link.getCompressor().getId()).toList();
            categories.add(buildValue(
                    category.getCode(), category.getName(), category.getId(),
                    selected, compressors, air, energyByMeter, mainMeter,
                    category.getCompressorKpiElectricMeter(),
                    categoryTargetService.effectiveTargets(category.getId(), effectiveYear, UNIT),
                    effectiveMonth, new ArrayList<>()));
        }

        CompressorKpiValueResponse main = buildValue(
                "COMPRESSED_AIR", "Compressed air", null,
                new ArrayList<>(activeIds), compressors, air, energyByMeter, mainMeter,
                company.getCompressorKpiElectricMeter(), targets,
                effectiveMonth, new ArrayList<>());

        return CompressorKpiResponse.builder()
                .unit(UNIT)
                .main(main)
                .categories(categories)
                .warnings(new ArrayList<>())
                .build();
    }

    /** Null meterId selects the main electric meter. */
    public void setMainMeter(Integer companyId, CompressorKpiMeterRequest request) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));
        company.setCompressorKpiElectricMeter(validateMeter(companyId, request.getMeterId()));
        companyRepository.save(company);
    }

    public void setCategoryMeter(Integer companyId, Long categoryId, CompressorKpiMeterRequest request) {
        KpiCategory category = findCategory(companyId, categoryId);
        category.setCompressorKpiElectricMeter(validateMeter(companyId, request.getMeterId()));
        category.setUpdatedOn(Instant.now());
        categoryRepository.save(category);
    }

    @Transactional(readOnly = true)
    public List<KpiCategoryResponse> getCategories(Integer companyId) {
        return categoryRepository.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(category -> KIND.equals(kind(category)))
                .map(this::toCategoryResponse)
                .toList();
    }

    public KpiCategoryResponse createCategory(Integer companyId, CompressorKpiCategoryRequest request, String username) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));
        String name = requireText(request.getName(), "Category name");
        String code = uniqueCode(companyId, defaultIfBlank(request.getCode(), slugify(name)), null);
        List<Compressor> selected = validateCompressors(companyId, request.getCompressorIds(), true);
        Instant now = Instant.now();
        KpiCategory category = categoryRepository.save(KpiCategory.builder()
                .company(company)
                .code(code)
                .name(name)
                .unit(UNIT)
                .kind(KIND)
                .compressorKpiEnabled(true)
                .archived(false)
                .createdBy(username)
                .createdOn(now)
                .updatedOn(now)
                .build());
        replaceCompressors(category, selected);
        return toCategoryResponse(category);
    }

    public KpiCategoryResponse updateCategory(
            Integer companyId, Long categoryId, CompressorKpiCategoryRequest request, String username) {
        KpiCategory category = findCategory(companyId, categoryId);
        if (request.getName() != null) category.setName(requireText(request.getName(), "Category name"));
        category.setUnit(UNIT);
        if (request.getArchived() != null) category.setArchived(request.getArchived());
        category.setUpdatedOn(Instant.now());
        category.setCreatedBy(category.getCreatedBy() == null ? username : category.getCreatedBy());
        categoryRepository.save(category);
        if (request.getCompressorIds() != null) {
            replaceCompressors(category, validateCompressors(companyId, request.getCompressorIds(), false));
        }
        return toCategoryResponse(category);
    }

    public void archiveCategory(Integer companyId, Long categoryId) {
        KpiCategory category = findCategory(companyId, categoryId);
        category.setArchived(true);
        category.setUpdatedOn(Instant.now());
        categoryRepository.save(category);
    }

    private Map<Integer, EnergyMonths> energyForMeters(
            List<ElectricMeter> meters, int year, ZoneId zone) {
        Instant from = LocalDate.of(year, 1, 1).atStartOfDay(zone).toInstant();
        Instant to = LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant();
        Map<Integer, EnergyMonths> byMeter = new HashMap<>();
        for (ElectricMeter meter : meters) {
            EnergyMonths months = new EnergyMonths();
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
                if (!Double.isFinite(kwh)) continue;
                int month = reading.getCreatedOn().atZone(zone).getMonthValue();
                months.energy[month] += kwh;
                months.hasData[month] = true;
            }
            byMeter.put(meter.getId(), months);
        }
        return byMeter;
    }

    private CompressorKpiValueResponse buildValue(
            String code, String name, Long categoryId,
            List<Integer> selectedIds, Map<Integer, Compressor> compressors,
            Map<Integer, AirMonths> air, Map<Integer, EnergyMonths> energyByMeter,
            ElectricMeter mainMeter, ElectricMeter selectedMeter,
            Map<Integer, Double> targets, int selectedMonth, List<String> extraWarnings) {
        List<String> warnings = new ArrayList<>(extraWarnings);
        List<String> names = new ArrayList<>();
        List<Integer> activeIds = new ArrayList<>();
        double[] monthAir = new double[13];
        boolean[] hasData = new boolean[13];
        for (Integer id : selectedIds) {
            Compressor compressor = compressors.get(id);
            if (compressor == null) continue;
            names.add(compressor.getName());
            if (Boolean.TRUE.equals(compressor.getArchived())) {
                warnings.add("Archived compressor excluded: " + compressor.getName());
                continue;
            }
            activeIds.add(id);
            AirMonths values = air.get(id);
            if (values != null) {
                for (int month = 1; month <= 12; month++) {
                    monthAir[month] += values.air[month];
                    hasData[month] |= values.hasData[month];
                }
            }
        }
        if (activeIds.isEmpty()) warnings.add("No active compressors are assigned.");

        ElectricMeter resolvedMeter = selectedMeter != null ? selectedMeter : mainMeter;
        if (resolvedMeter == null) {
            warnings.add("No main electric meter is configured. Select a meter for the kWh/m3 intensity.");
        }
        EnergyMonths monthEnergy = resolvedMeter == null ? null : energyByMeter.get(resolvedMeter.getId());

        List<CompressorKpiValueResponse.Monthly> monthly = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            monthly.add(new CompressorKpiValueResponse.Monthly(month, period(
                    monthAir[month], monthEnergy == null ? 0 : monthEnergy.energy[month],
                    hasData[month] && monthEnergy != null && monthEnergy.hasData[month],
                    targets.get(month), activeIds.size())));
        }
        double ytdAir = 0;
        double ytdEnergy = 0;
        boolean ytdHasData = false;
        boolean ytdHasEnergy = false;
        for (int month = 1; month <= selectedMonth; month++) {
            ytdAir += monthAir[month];
            ytdEnergy += monthEnergy == null ? 0 : monthEnergy.energy[month];
            ytdHasData |= hasData[month];
            ytdHasEnergy |= monthEnergy != null && monthEnergy.hasData[month];
        }
        CompressorKpiPeriodResponse month = period(
                monthAir[selectedMonth],
                monthEnergy == null ? 0 : monthEnergy.energy[selectedMonth],
                hasData[selectedMonth] && monthEnergy != null && monthEnergy.hasData[selectedMonth],
                targets.get(selectedMonth), activeIds.size());
        CompressorKpiPeriodResponse ytd = period(
                ytdAir, ytdEnergy, ytdHasData && ytdHasEnergy, null, activeIds.size());

        return CompressorKpiValueResponse.builder()
                .code(code).name(name).categoryId(categoryId).unit(UNIT)
                .compressorCount(activeIds.size()).compressorIds(activeIds).compressorNames(names)
                .selectedMeterId(selectedMeter == null ? null : selectedMeter.getId())
                .electricMeterId(resolvedMeter == null ? null : resolvedMeter.getId())
                .electricMeterName(resolvedMeter == null ? null : resolvedMeter.getName())
                .usingMainMeter(selectedMeter == null)
                .month(month).ytd(ytd).monthly(monthly).warnings(warnings)
                .build();
    }

    private CompressorKpiPeriodResponse period(
            double air, double energy, boolean hasData, Double target, int compressorCount) {
        Double intensity = hasData && air > 0 && energy >= 0 ? round(energy / air, 6) : null;
        String status;
        if (compressorCount == 0) {
            status = "NO_COMPRESSORS";
        } else if (!hasData || intensity == null) {
            status = "NO_DATA";
        } else if (target == null || target <= 0) {
            status = "NO_TARGET";
        } else {
            status = intensity > target ? "OVER_TARGET"
                    : intensity < target ? "UNDER_TARGET" : "ON_TARGET";
        }
        Double deviation = target == null || intensity == null ? null : round(intensity - target, 6);
        Double percent = target == null || target <= 0 || intensity == null
                ? null : round((intensity - target) / target * 100, 2);
        return CompressorKpiPeriodResponse.builder()
                .airM3(round(air, 3))
                .energyKwh(round(energy, 3))
                .intensityKwhPerM3(intensity)
                .target(target).deviation(deviation).deviationPercent(percent)
                .status(status).build();
    }

    private void replaceCompressors(KpiCategory category, List<Compressor> compressors) {
        categoryCompressorRepository.deleteAllByCategory_Id(category.getId());
        categoryCompressorRepository.flush();
        categoryCompressorRepository.saveAll(compressors.stream()
                .map(compressor -> KpiCategoryCompressor.builder()
                        .category(category).compressor(compressor).build())
                .toList());
    }

    private List<Compressor> validateCompressors(Integer companyId, List<Integer> ids, boolean requireOne) {
        List<Integer> safeIds = ids == null ? List.of() : ids;
        if (requireOne && safeIds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least one compressor");
        }
        List<Compressor> result = new ArrayList<>();
        for (Integer id : new LinkedHashSet<>(safeIds)) {
            if (id == null || id <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid compressor ID");
            }
            Compressor compressor = compressorRepository.findByIdAndCompany_Id(id, companyId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Compressor not found"));
            result.add(compressor);
        }
        return result;
    }

    private ElectricMeter validateMeter(Integer companyId, Integer meterId) {
        if (meterId == null) return null;
        ElectricMeter meter = electricMeterRepository.findByIdAndCompany_Id(meterId, companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Electric meter not found"));
        if (Boolean.TRUE.equals(meter.getArchived())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select an active electric meter");
        }
        return meter;
    }

    private KpiCategoryResponse toCategoryResponse(KpiCategory category) {
        List<KpiCategoryCompressor> links =
                categoryCompressorRepository.findAllByCategory_IdOrderByIdAsc(category.getId());
        return KpiCategoryResponse.builder()
                .id(category.getId()).code(category.getCode()).name(category.getName())
                .unit(UNIT).kind(KIND)
                .archived(Boolean.TRUE.equals(category.getArchived()))
                .compressorKpiEnabled(Boolean.TRUE.equals(category.getCompressorKpiEnabled()))
                .meterIds(List.of()).meterNames(List.of())
                .productionGroupIds(List.of()).productionGroupNames(List.of())
                .compressorIds(links.stream().map(link -> link.getCompressor().getId()).toList())
                .compressorNames(links.stream().map(link -> link.getCompressor().getName()).toList())
                .compressorKpiElectricMeterId(category.getCompressorKpiElectricMeter() == null
                        ? null : category.getCompressorKpiElectricMeter().getId())
                .compressorKpiElectricMeterName(category.getCompressorKpiElectricMeter() == null
                        ? null : category.getCompressorKpiElectricMeter().getName())
                .createdOn(category.getCreatedOn()).updatedOn(category.getUpdatedOn())
                .build();
    }

    private KpiCategory findCategory(Integer companyId, Long id) {
        return categoryRepository.findByIdAndCompany_Id(id, companyId)
                .filter(category -> KIND.equals(kind(category)))
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Compressor KPI category not found"));
    }

    private String uniqueCode(Integer companyId, String requested, Long exceptId) {
        String base = slugify(requested);
        String candidate = base;
        int suffix = 2;
        while (categoryRepository.findByCompany_IdAndCode(companyId, candidate)
                .filter(existing -> !existing.getId().equals(exceptId))
                .isPresent()) {
            candidate = base + "-" + suffix++;
        }
        return candidate;
    }

    private String slugify(String value) {
        String slug = value == null ? "" : value.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return slug.isBlank() ? "compressed-air" : slug;
    }

    private String requireText(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        return trimmed;
    }

    private String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String kind(KpiCategory category) {
        return category.getKind() == null ? "ELECTRICITY" : category.getKind();
    }

    private double round(double value, int decimals) {
        double factor = Math.pow(10, decimals);
        return Math.round(value * factor) / factor;
    }

    private static final class EnergyMonths {
        private final double[] energy = new double[13];
        private final boolean[] hasData = new boolean[13];
    }

    private static final class AirMonths {
        private final double[] air = new double[13];
        private final boolean[] hasData = new boolean[13];

        private void add(int month, double quantity) {
            air[month] += quantity;
            hasData[month] = true;
        }
    }
}
