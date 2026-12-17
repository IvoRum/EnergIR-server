package com.example.energier.server.service;

import com.example.energier.server.model.request.CreateKpiCategoryRequest;
import com.example.energier.server.model.request.UpdateKpiCategoryRequest;
import com.example.energier.server.model.responce.KpiCategoryResponse;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.GasMeter;
import com.example.energier.server.persistence.GroupModule;
import com.example.energier.server.persistence.GroupNode;
import com.example.energier.server.persistence.KpiCategoryGasGroup;
import com.example.energier.server.persistence.KpiCategory;
import com.example.energier.server.persistence.KpiCategoryCompressor;
import com.example.energier.server.persistence.KpiCategoryGasMeter;
import com.example.energier.server.persistence.KpiCategoryMeter;
import com.example.energier.server.persistence.KpiCategoryProductionGroup;
import com.example.energier.server.persistence.ProductGroup;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.repository.GasMeterRepository;
import com.example.energier.server.repository.GroupNodeRepository;
import com.example.energier.server.repository.KpiCategoryGasGroupRepository;
import com.example.energier.server.repository.KpiCategoryCompressorRepository;
import com.example.energier.server.repository.KpiCategoryGasMeterRepository;
import com.example.energier.server.repository.KpiCategoryMeterRepository;
import com.example.energier.server.repository.KpiCategoryProductionGroupRepository;
import com.example.energier.server.repository.KpiCategoryRepository;
import com.example.energier.server.repository.ProductGroupRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Client-defined KPI categories. Categories are stored in the database, not in
 * an enum; clients choose the electric or gas meters that belong to each
 * category and optionally the production groups used as the denominator.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class KpiCategoryService {

    private final KpiCategoryRepository categoryRepository;
    private final KpiCategoryMeterRepository categoryMeterRepository;
    private final KpiCategoryGasMeterRepository categoryGasMeterRepository;
    private final KpiCategoryProductionGroupRepository categoryProductionGroupRepository;
    private final KpiCategoryCompressorRepository categoryCompressorRepository;
    private final ElectricMeterRepository electricMeterRepository;
    private final GasMeterRepository gasMeterRepository;
    private final GroupNodeRepository groupNodeRepository;
    private final KpiCategoryGasGroupRepository categoryGasGroupRepository;
    private final ProductGroupRepository productGroupRepository;
    private final CompanyRepository companyRepository;

    @Transactional(readOnly = true)
    public List<KpiCategoryResponse> getAll(Integer companyId) {
        return getAll(companyId, "ELECTRICITY");
    }

    /**
     * Categories for one workspace, including archived and soft-deleted rows.
     * The KPI itself only consumes active rows; the management page uses the
     * full list to show its Active, Archived and Deleted tabs.
     */
    @Transactional(readOnly = true)
    public List<KpiCategoryResponse> getAll(Integer companyId, String kind) {
        String requestedKind = normalizeKind(kind);
        return categoryRepository.findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .filter(category -> requestedKind.equals(kind(category)))
                .map(category -> toResponse(companyId, category))
                .toList();
    }

    @Transactional(readOnly = true)
    public KpiCategoryResponse getById(Integer companyId, Long id) {
        return toResponse(companyId, findCategory(companyId, id));
    }

    public KpiCategoryResponse create(
            Integer companyId, CreateKpiCategoryRequest request, String username) {
        String name = requireText(request.getName(), "Category name");
        String code = uniqueCode(companyId, defaultIfBlank(request.getCode(), slugify(name)), null);
        String unit = defaultIfBlank(request.getUnit(), "kWh/kg");
        String kind = normalizeKind(request.getKind());

        KpiCategory category = KpiCategory.builder()
                .company(companyRepository.findById(companyId)
                        .orElseThrow(() -> new ResponseStatusException(
                                HttpStatus.NOT_FOUND, "Company not found")))
                .code(code)
                .name(name)
                .unit(unit)
                .archived(false)
                .deleted(false)
                .kind(kind)
                .compressorKpiEnabled(false)
                .createdBy(username)
                .createdOn(Instant.now())
                .updatedOn(Instant.now())
                .build();
        category = categoryRepository.save(category);

        if ("GAS".equals(kind)) {
            configureGasSource(companyId, category, request.getGasSource(), request.getGasCoefficient(),
                    request.getGasMeterIds(), request.getGasGroupIds());
        } else {
            replaceMeters(companyId, category, request.getMeterIds());
        }
        replaceProductionGroups(companyId, category, request.getProductionGroupIds());
        return toResponse(companyId, category);
    }

    public KpiCategoryResponse update(
            Integer companyId, Long id, UpdateKpiCategoryRequest request, String username) {
        KpiCategory category = findCategory(companyId, id);

        if (request.getName() != null) {
            category.setName(requireText(request.getName(), "Category name"));
        }
        if (request.getUnit() != null && !request.getUnit().isBlank()) {
            category.setUnit(request.getUnit().trim());
        }
        if (request.getArchived() != null) {
            category.setArchived(request.getArchived());
            if (request.getArchived()) {
                category.setDeleted(false);
            }
        }
        category.setUpdatedOn(Instant.now());
        category = categoryRepository.save(category);

        if ("GAS".equals(kind(category))) {
            if (request.getGasSource() != null || request.getGasCoefficient() != null
                    || request.getGasMeterIds() != null || request.getGasGroupIds() != null) {
                configureGasSource(companyId, category, request.getGasSource(), request.getGasCoefficient(),
                        request.getGasMeterIds(), request.getGasGroupIds());
            }
        } else if (request.getMeterIds() != null) {
            replaceMeters(companyId, category, request.getMeterIds());
        }
        if (request.getProductionGroupIds() != null) {
            replaceProductionGroups(companyId, category, request.getProductionGroupIds());
        }
        return toResponse(companyId, category);
    }

    public void archive(Integer companyId, Long id) {
        KpiCategory category = findCategory(companyId, id);
        category.setArchived(true);
        category.setDeleted(false);
        category.setUpdatedOn(Instant.now());
        categoryRepository.save(category);
    }

    /** Soft delete: keeps the category, its assignments and targets for restore. */
    public void delete(Integer companyId, Long id) {
        KpiCategory category = findCategory(companyId, id);
        category.setDeleted(true);
        category.setArchived(false);
        category.setUpdatedOn(Instant.now());
        categoryRepository.save(category);
    }

    public void restore(Integer companyId, Long id) {
        KpiCategory category = findCategory(companyId, id);
        category.setDeleted(false);
        category.setArchived(false);
        category.setUpdatedOn(Instant.now());
        categoryRepository.save(category);
    }

    /** Meters assigned to a category, scoped to the company. */
    @Transactional(readOnly = true)
    public List<ElectricMeter> meters(Long categoryId) {
        return categoryMeterRepository.findAllByCategory_IdOrderByIdAsc(categoryId).stream()
                .map(KpiCategoryMeter::getMeter)
                .toList();
    }

    /** Production groups selected for a category; empty means total production. */
    @Transactional(readOnly = true)
    public List<ProductGroup> productionGroups(Long categoryId) {
        return categoryProductionGroupRepository.findAllByCategory_IdOrderByIdAsc(categoryId).stream()
                .map(KpiCategoryProductionGroup::getProductGroup)
                .toList();
    }

    private void replaceMeters(Integer companyId, KpiCategory category, List<Integer> meterIds) {
        categoryMeterRepository.deleteAllByCategory_Id(category.getId());
        if (meterIds == null || meterIds.isEmpty()) {
            return;
        }
        Map<Integer, ElectricMeter> byId = electricMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .collect(Collectors.toMap(ElectricMeter::getId, Function.identity()));
        List<KpiCategoryMeter> rows = new ArrayList<>();
        Instant now = Instant.now();
        for (Integer meterId : new LinkedHashSet<>(meterIds)) {
            ElectricMeter meter = byId.get(meterId);
            if (meter == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Electric meter " + meterId + " not found");
            }
            rows.add(KpiCategoryMeter.builder()
                    .category(category)
                    .meter(meter)
                    .createdOn(now)
                    .build());
        }
        categoryMeterRepository.saveAll(rows);
    }

    private void configureGasSource(Integer companyId, KpiCategory category, String requestedSource,
                                    Double requestedCoefficient, List<Integer> meterIds, List<Integer> groupIds) {
        String source = requestedSource == null ? gasSource(category)
                : requestedSource.trim().toUpperCase(Locale.ROOT);
        if (!Set.of("METERS", "GROUPS", "COEFFICIENT").contains(source)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported gas source: " + source);
        }
        List<Integer> selectedMeters = meterIds != null ? meterIds : categoryGasMeterRepository
                .findAllByCategory_IdOrderByIdAsc(category.getId()).stream()
                .map(row -> row.getGasMeter().getId()).toList();
        List<Integer> selectedGroups = groupIds != null ? groupIds : categoryGasGroupRepository
                .findAllByCategory_IdOrderByIdAsc(category.getId()).stream()
                .map(row -> row.getGasGroup().getId()).toList();
        double coefficient = requestedCoefficient != null ? requestedCoefficient
                : category.getGasCoefficient() == null ? 1.0 : category.getGasCoefficient();
        if ("COEFFICIENT".equals(source)) {
            if (!Double.isFinite(coefficient) || coefficient <= 0) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Gas coefficient must be finite and positive");
            }
            if (new LinkedHashSet<>(selectedMeters).size() != 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select exactly one reference gas meter");
            }
        }
        if ("GROUPS".equals(source) && selectedGroups.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select at least one gas group");
        }
        category.setGasSource(source);
        category.setGasCoefficient("COEFFICIENT".equals(source) ? coefficient : null);
        replaceGasMeters(companyId, category, "GROUPS".equals(source) ? List.of() : selectedMeters);
        replaceGasGroups(companyId, category, "GROUPS".equals(source) ? selectedGroups : List.of());
    }

    private String gasSource(KpiCategory category) {
        return category.getGasSource() == null ? "METERS" : category.getGasSource();
    }

    private void replaceGasGroups(Integer companyId, KpiCategory category, List<Integer> groupIds) {
        Map<Integer, GroupNode> byId = groupNodeRepository
                .findAllByCompany_IdAndModuleOrderByIdAsc(companyId, GroupModule.GAS).stream()
                .collect(Collectors.toMap(GroupNode::getId, Function.identity()));
        List<KpiCategoryGasGroup> rows = new ArrayList<>();
        for (Integer groupId : new LinkedHashSet<>(groupIds)) {
            GroupNode group = byId.get(groupId);
            if (group == null || Boolean.TRUE.equals(group.getArchived())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Active gas group " + groupId + " not found");
            }
            rows.add(KpiCategoryGasGroup.builder().category(category).gasGroup(group).createdOn(Instant.now()).build());
        }
        categoryGasGroupRepository.deleteAllByCategory_Id(category.getId());
        categoryGasGroupRepository.flush();
        categoryGasGroupRepository.saveAll(rows);
    }

    private void replaceGasMeters(Integer companyId, KpiCategory category, List<Integer> meterIds) {
        categoryGasMeterRepository.deleteAllByCategory_Id(category.getId());
        categoryGasMeterRepository.flush();
        if (meterIds == null || meterIds.isEmpty()) {
            return;
        }
        Map<Integer, GasMeter> byId = gasMeterRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .collect(Collectors.toMap(GasMeter::getId, Function.identity()));
        List<KpiCategoryGasMeter> rows = new ArrayList<>();
        Instant now = Instant.now();
        for (Integer meterId : new LinkedHashSet<>(meterIds)) {
            GasMeter meter = byId.get(meterId);
            if (meter == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Gas meter " + meterId + " not found");
            }
            rows.add(KpiCategoryGasMeter.builder()
                    .category(category)
                    .gasMeter(meter)
                    .createdOn(now)
                    .build());
        }
        categoryGasMeterRepository.saveAll(rows);
    }

    private void replaceProductionGroups(
            Integer companyId, KpiCategory category, List<Integer> productionGroupIds) {
        categoryProductionGroupRepository.deleteAllByCategory_Id(category.getId());
        // Delete old assignments before reinserting the same unique pair on edit.
        categoryProductionGroupRepository.flush();
        if (productionGroupIds == null || productionGroupIds.isEmpty()) {
            return;
        }
        Map<Integer, ProductGroup> byId = productGroupRepository
                .findAllByCompany_IdOrderByIdAsc(companyId).stream()
                .collect(Collectors.toMap(ProductGroup::getId, Function.identity()));
        List<KpiCategoryProductionGroup> rows = new ArrayList<>();
        Instant now = Instant.now();
        for (Integer groupId : new LinkedHashSet<>(productionGroupIds)) {
            ProductGroup group = byId.get(groupId);
            if (group == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Product group " + groupId + " not found");
            }
            rows.add(KpiCategoryProductionGroup.builder()
                    .category(category)
                    .productGroup(group)
                    .createdOn(now)
                    .build());
        }
        categoryProductionGroupRepository.saveAll(rows);
    }

    private KpiCategoryResponse toResponse(Integer companyId, KpiCategory category) {
        List<KpiCategoryMeter> meterRows =
                categoryMeterRepository.findAllByCategory_IdOrderByIdAsc(category.getId());
        List<KpiCategoryGasMeter> gasMeterRows =
                categoryGasMeterRepository.findAllByCategory_IdOrderByIdAsc(category.getId());
        List<KpiCategoryGasGroup> gasGroupRows =
                categoryGasGroupRepository.findAllByCategory_IdOrderByIdAsc(category.getId());
        List<KpiCategoryProductionGroup> groupRows =
                categoryProductionGroupRepository.findAllByCategory_IdOrderByIdAsc(category.getId());
        List<KpiCategoryCompressor> compressorRows =
                categoryCompressorRepository.findAllByCategory_IdOrderByIdAsc(category.getId());

        return KpiCategoryResponse.builder()
                .id(category.getId())
                .code(category.getCode())
                .name(category.getName())
                .unit(category.getUnit())
                .kind(kind(category))
                .archived(Boolean.TRUE.equals(category.getArchived()))
                .deleted(Boolean.TRUE.equals(category.getDeleted()))
                .compressorKpiEnabled(Boolean.TRUE.equals(category.getCompressorKpiEnabled()))
                .meterIds(meterRows.stream().map(row -> row.getMeter().getId()).toList())
                .meterNames(meterRows.stream().map(row -> row.getMeter().getName()).toList())
                .gasMeterIds(gasMeterRows.stream().map(row -> row.getGasMeter().getId()).toList())
                .gasMeterNames(gasMeterRows.stream().map(row -> row.getGasMeter().getName()).toList())
                .gasSource(gasSource(category))
                .gasCoefficient(category.getGasCoefficient())
                .gasGroupIds(gasGroupRows.stream().map(row -> row.getGasGroup().getId()).toList())
                .gasGroupNames(gasGroupRows.stream().map(row -> row.getGasGroup().getName()).toList())
                .productionGroupIds(groupRows.stream().map(row -> row.getProductGroup().getId()).toList())
                .productionGroupNames(groupRows.stream().map(row -> row.getProductGroup().getName()).toList())
                .compressorIds(compressorRows.stream().map(row -> row.getCompressor().getId()).toList())
                .compressorNames(compressorRows.stream().map(row -> row.getCompressor().getName()).toList())
                .compressorKpiElectricMeterId(category.getCompressorKpiElectricMeter() == null
                        ? null : category.getCompressorKpiElectricMeter().getId())
                .compressorKpiElectricMeterName(category.getCompressorKpiElectricMeter() == null
                        ? null : category.getCompressorKpiElectricMeter().getName())
                .createdOn(category.getCreatedOn())
                .updatedOn(category.getUpdatedOn())
                .build();
    }

    private String normalizeKind(String value) {
        if (value == null || value.isBlank()) {
            return "ELECTRICITY";
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if ("ELECTRICITY".equals(normalized)
                || "GAS".equals(normalized)
                || "COMPRESSED_AIR".equals(normalized)) {
            return normalized;
        }
        throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Unsupported KPI category kind: " + value);
    }

    private String kind(KpiCategory category) {
        return category.getKind() == null ? "ELECTRICITY" : category.getKind();
    }

    private KpiCategory findCategory(Integer companyId, Long id) {
        return categoryRepository.findByIdAndCompany_Id(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "KPI category with id " + id + " not found"));
    }

    private String uniqueCode(Integer companyId, String requested, Long exceptId) {
        String base = slugify(requested);
        String candidate = base;
        int suffix = 2;
        while (true) {
            var existing = categoryRepository.findByCompany_IdAndCode(companyId, candidate);
            if (existing.isEmpty() || existing.get().getId().equals(exceptId)) {
                return candidate;
            }
            candidate = base + "-" + suffix++;
        }
    }

    private String slugify(String value) {
        String slug = value == null ? "" : value.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return slug.isBlank() ? "category" : slug;
    }

    private String requireText(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        return trimmed;
    }

    private String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
