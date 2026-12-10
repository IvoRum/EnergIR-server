package com.example.energier.server;

import com.example.energier.server.model.request.CreateKpiCategoryRequest;
import com.example.energier.server.model.responce.KpiCategoryResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.GasMeter;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.repository.GasMeterRepository;
import com.example.energier.server.service.KpiCategoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Exercises the category lifecycle used by the embedded KPI management page. */
@SpringBootTest
@Transactional
class KpiCategoryServiceTests {

    @Autowired
    private KpiCategoryService categoryService;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private ElectricMeterRepository electricMeterRepository;
    @Autowired
    private GasMeterRepository gasMeterRepository;

    private KpiCategoryResponse find(List<KpiCategoryResponse> categories, Long id) {
        return categories.stream()
                .filter(category -> category.getId().equals(id))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void createsArchivesDeletesAndRestoresElectricAndGasCategories() {
        Instant now = Instant.now();
        Company company = companyRepository.save(Company.builder()
                .name("KPI category test")
                .code("kpi-category-test-" + System.nanoTime())
                .createdOn(now)
                .build());

        ElectricMeter electricMeter = electricMeterRepository.save(ElectricMeter.builder()
                .company(company)
                .edgeId("category-edge")
                .edgeMeterId(1)
                .address(1)
                .name("Category electric meter")
                .manufacturer("Siemens")
                .model("PAC3120")
                .active(true)
                .main(false)
                .archived(false)
                .createdOn(now)
                .build());

        GasMeter gasMeter = gasMeterRepository.save(GasMeter.builder()
                .company(company)
                .name("Category gas meter")
                .unit("cubic_meters")
                .status("active")
                .currentValue(0)
                .archived(false)
                .createdOn(now)
                .build());

        KpiCategoryResponse electric = categoryService.create(company.getId(),
                CreateKpiCategoryRequest.builder()
                        .name("Electric category")
                        .kind("ELECTRICITY")
                        .meterIds(List.of(electricMeter.getId()))
                        .build(),
                "tester");
        assertEquals("ELECTRICITY", electric.getKind());
        assertEquals(List.of(electricMeter.getId()), electric.getMeterIds());
        assertTrue(electric.getGasMeterIds().isEmpty());

        KpiCategoryResponse gas = categoryService.create(company.getId(),
                CreateKpiCategoryRequest.builder()
                        .name("Gas category")
                        .kind("GAS")
                        .gasMeterIds(List.of(gasMeter.getId()))
                        .build(),
                "tester");
        assertEquals("GAS", gas.getKind());
        assertEquals(List.of(gasMeter.getId()), gas.getGasMeterIds());
        assertEquals(List.of("Category gas meter"), gas.getGasMeterNames());
        assertTrue(gas.getMeterIds().isEmpty());

        assertEquals(1, categoryService.getAll(company.getId(), "GAS").size());
        assertEquals(1, categoryService.getAll(company.getId(), "ELECTRICITY").size());

        categoryService.archive(company.getId(), gas.getId());
        KpiCategoryResponse archived = find(categoryService.getAll(company.getId(), "GAS"), gas.getId());
        assertTrue(archived.isArchived());
        assertFalse(archived.isDeleted());

        categoryService.delete(company.getId(), electric.getId());
        KpiCategoryResponse deleted = find(
                categoryService.getAll(company.getId(), "ELECTRICITY"), electric.getId());
        assertTrue(deleted.isDeleted());
        assertFalse(deleted.isArchived());

        categoryService.restore(company.getId(), electric.getId());
        KpiCategoryResponse restored = find(
                categoryService.getAll(company.getId(), "ELECTRICITY"), electric.getId());
        assertFalse(restored.isDeleted());
        assertFalse(restored.isArchived());

        categoryService.restore(company.getId(), gas.getId());
        KpiCategoryResponse restoredGas = find(categoryService.getAll(company.getId(), "GAS"), gas.getId());
        assertFalse(restoredGas.isDeleted());
        assertFalse(restoredGas.isArchived());
    }
}
