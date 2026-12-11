package com.example.energier.server;

import com.example.energier.server.model.responce.EnergyKpiResponse;
import com.example.energier.server.model.responce.KpiValueResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.persistence.GasMeter;
import com.example.energier.server.persistence.GasReading;
import com.example.energier.server.persistence.KpiCategory;
import com.example.energier.server.persistence.KpiCategoryGasMeter;
import com.example.energier.server.persistence.KpiCategoryMeter;
import com.example.energier.server.persistence.KpiCategoryTarget;
import com.example.energier.server.persistence.KpiTarget;
import com.example.energier.server.persistence.Product;
import com.example.energier.server.persistence.ProductGroup;
import com.example.energier.server.persistence.ProductionRecord;
import com.example.energier.server.persistence.UtilityCost;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.repository.GasMeterRepository;
import com.example.energier.server.repository.GasReadingRepository;
import com.example.energier.server.repository.KpiCategoryGasMeterRepository;
import com.example.energier.server.repository.KpiCategoryMeterRepository;
import com.example.energier.server.repository.KpiCategoryRepository;
import com.example.energier.server.repository.KpiCategoryTargetRepository;
import com.example.energier.server.repository.KpiTargetRepository;
import com.example.energier.server.repository.ProductGroupRepository;
import com.example.energier.server.repository.ProductRepository;
import com.example.energier.server.repository.ProductionRecordRepository;
import com.example.energier.server.repository.UtilityCostRepository;
import com.example.energier.server.service.KpiService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** Exercises the KPI repository queries and the calculation path with test data. */
@SpringBootTest
@Transactional
class KpiServiceTests {

    @Autowired
    private KpiService kpiService;
    @Autowired
    private CompanyRepository companyRepository;
    @Autowired
    private ElectricMeterRepository electricMeterRepository;
    @Autowired
    private ElectricMeterEnergyReadingRepository electricReadingRepository;
    @Autowired
    private ProductGroupRepository productGroupRepository;
    @Autowired
    private ProductRepository productRepository;
    @Autowired
    private ProductionRecordRepository productionRecordRepository;
    @Autowired
    private KpiCategoryRepository kpiCategoryRepository;
    @Autowired
    private KpiCategoryMeterRepository kpiCategoryMeterRepository;
    @Autowired
    private KpiCategoryGasMeterRepository kpiCategoryGasMeterRepository;
    @Autowired
    private KpiCategoryTargetRepository kpiCategoryTargetRepository;
    @Autowired
    private GasMeterRepository gasMeterRepository;
    @Autowired
    private GasReadingRepository gasReadingRepository;
    @Autowired
    private UtilityCostRepository utilityCostRepository;
    @Autowired
    private KpiTargetRepository kpiTargetRepository;

    @Test
    void emptyCompanyReturnsNoDataRows() {
        EnergyKpiResponse response = kpiService.getEnergyKpis(999_999, 2025, 5);

        assertNotNull(response);
        assertEquals(2025, response.getYear());
        assertEquals(5, response.getMonth());
        assertNotNull(response.getWater());
        assertNotNull(response.getGas());
        assertNotNull(response.getElectricity());
        assertEquals("NO_DATA", response.getElectricity().getYtd().getStatus());
        assertEquals(0, response.getElectricityCategories().size());
        assertEquals(0, response.getElectricityMeters().size());
    }

    @Test
    void calculatesClientDefinedElectricCategoryKpi() {
        Instant now = Instant.now();
        Company company = companyRepository.save(Company.builder()
                .name("KPI test")
                .code("kpi-test-" + System.nanoTime())
                .createdOn(now)
                .build());

        ProductGroup group = productGroupRepository.save(ProductGroup.builder()
                .company(company)
                .name("KM")
                .color("#f97316")
                .createdOn(now)
                .build());

        Product product = productRepository.save(Product.builder()
                .company(company)
                .group(group)
                .name("Milk")
                .unit("kilograms")
                .archived(false)
                .createdOn(now)
                .build());

        productionRecordRepository.save(ProductionRecord.builder()
                .product(product)
                .quantity(1000.0)
                .recordedOn(Instant.parse("2025-01-15T12:00:00Z"))
                .createdOn(now)
                .build());

        ElectricMeter meter = electricMeterRepository.save(ElectricMeter.builder()
                .company(company)
                .edgeId("kpi-edge")
                .edgeMeterId(1)
                .address(1)
                .name("MKP meter")
                .manufacturer("Siemens")
                .model("PAC3120")
                .active(true)
                .main(false)
                .archived(false)
                .createdOn(now)
                .build());

        KpiCategory category = kpiCategoryRepository.save(KpiCategory.builder()
                .company(company)
                .code("mkp")
                .name("MKP")
                .unit("kWh/kg")
                .archived(false)
                .createdOn(now)
                .updatedOn(now)
                .build());
        kpiCategoryMeterRepository.save(KpiCategoryMeter.builder()
                .category(category)
                .meter(meter)
                .createdOn(now)
                .build());
        kpiCategoryTargetRepository.save(KpiCategoryTarget.builder()
                .category(category)
                .year(2025)
                .month(1)
                .targetValue(0.2)
                .unit("kWh/kg")
                .createdOn(now)
                .updatedOn(now)
                .updatedBy("test")
                .build());

        electricReadingRepository.save(ElectricMeterEnergyReading.builder()
                .meter(meter)
                .totalActiveEnergyImportTariff1(0.0)
                .createdOn(Instant.parse("2025-01-01T00:00:00Z"))
                .build());
        electricReadingRepository.save(ElectricMeterEnergyReading.builder()
                .meter(meter)
                .totalActiveEnergyImportTariff1(100_000.0)
                .createdOn(Instant.parse("2025-01-15T12:00:00Z"))
                .build());

        EnergyKpiResponse response = kpiService.getEnergyKpis(company.getId(), 2025, 1);

        KpiValueResponse categoryRow = response.getElectricityCategories().get(0);
        assertEquals("mkp", categoryRow.getCode());
        assertEquals(category.getId(), categoryRow.getCategoryId());
        assertEquals(100.0, categoryRow.getYtd().getEnergy(), 0.0001);
        assertEquals(1000.0, categoryRow.getYtd().getProductionKg(), 0.0001);
        assertEquals(0.1, categoryRow.getYtd().getActual(), 0.000001);
        assertEquals(0.2, categoryRow.getYtd().getTarget(), 0.000001);
        assertEquals("UNDER_TARGET", categoryRow.getYtd().getStatus());

        KpiValueResponse meterRow = response.getElectricityMeters().get(0);
        assertEquals("mkp", meterRow.getCode());
        assertEquals(meter.getId(), meterRow.getMeterId());
        assertEquals(category.getId(), meterRow.getCategoryId());
        assertEquals(0.1, meterRow.getYtd().getActual(), 0.000001);

        assertEquals(0.1, response.getElectricity().getYtd().getActual(), 0.000001);
    }

    @Test
    void gasKpiUsesKwhPerKgAndConvertsLegacyTargets() {
        Instant now = Instant.now();
        Company company = companyRepository.save(Company.builder()
                .name("Gas KPI test")
                .code("gas-kpi-test-" + System.nanoTime())
                .createdOn(now)
                .build());

        Product product = productRepository.save(Product.builder()
                .company(company)
                .name("Gas KPI product")
                .unit("kilograms")
                .archived(false)
                .createdOn(now)
                .build());

        productionRecordRepository.save(ProductionRecord.builder()
                .product(product)
                .quantity(1000.0)
                .recordedOn(Instant.parse("2025-01-15T12:00:00Z"))
                .createdOn(now)
                .build());
        productionRecordRepository.save(ProductionRecord.builder()
                .product(product)
                .quantity(1000.0)
                .recordedOn(Instant.parse("2025-02-15T12:00:00Z"))
                .createdOn(now)
                .build());

        GasMeter meter = gasMeterRepository.save(GasMeter.builder()
                .company(company)
                .name("Gas main")
                .unit("cubic_meters")
                .status("active")
                .currentValue(150.0)
                .lastUpdated(now)
                .archived(false)
                .createdOn(now)
                .build());
        gasReadingRepository.save(GasReading.builder()
                .meter(meter)
                .value(100.0)
                .recordedOn(Instant.parse("2025-01-15T12:00:00Z"))
                .createdOn(now)
                .build());
        gasReadingRepository.save(GasReading.builder()
                .meter(meter)
                .value(50.0)
                .recordedOn(Instant.parse("2025-02-15T12:00:00Z"))
                .createdOn(now)
                .build());

        utilityCostRepository.save(UtilityCost.builder()
                .company(company)
                .type("gas")
                .year(2025)
                .month(1)
                .unitPrice(new BigDecimal("20"))
                .unit("MWh")
                .heatValue(12.0)
                .createdOn(now)
                .build());
        utilityCostRepository.save(UtilityCost.builder()
                .company(company)
                .type("gas")
                .year(2025)
                .month(2)
                .unitPrice(new BigDecimal("20"))
                .unit("MWh")
                .heatValue(10.0)
                .createdOn(now)
                .build());

        // Legacy gas targets were stored in m3/kg. They must be converted to
        // kWh/kg with the same monthly heat value as the actual.
        kpiTargetRepository.save(KpiTarget.builder()
                .company(company)
                .code("GAS")
                .year(2025)
                .month(1)
                .targetValue(0.05)
                .unit("m3/kg")
                .createdOn(now)
                .updatedOn(now)
                .updatedBy("test")
                .build());
        kpiTargetRepository.save(KpiTarget.builder()
                .company(company)
                .code("GAS")
                .year(2025)
                .month(2)
                .targetValue(0.05)
                .unit("m3/kg")
                .createdOn(now)
                .updatedOn(now)
                .updatedBy("test")
                .build());

        KpiCategory gasCategory = kpiCategoryRepository.save(KpiCategory.builder()
                .company(company)
                .code("gas-boiler")
                .name("Gas boiler")
                .unit("kWh/kg")
                .kind("GAS")
                .archived(false)
                .deleted(false)
                .compressorKpiEnabled(false)
                .createdOn(now)
                .updatedOn(now)
                .build());
        kpiCategoryGasMeterRepository.save(KpiCategoryGasMeter.builder()
                .category(gasCategory)
                .gasMeter(meter)
                .createdOn(now)
                .build());

        EnergyKpiResponse response = kpiService.getEnergyKpis(company.getId(), 2025, 2);
        KpiValueResponse gas = response.getGas();

        assertEquals("kWh/kg", gas.getUnit());
        assertEquals("kWh", gas.getMonth().getEnergyUnit());
        assertEquals(500.0, gas.getMonth().getEnergy(), 0.0001);
        assertEquals(1000.0, gas.getMonth().getProductionKg(), 0.0001);
        assertEquals(0.5, gas.getMonth().getActual(), 0.000001);
        assertEquals(0.5, gas.getMonth().getTarget(), 0.000001);
        assertEquals("ON_TARGET", gas.getMonth().getStatus());

        assertEquals(1700.0, gas.getYtd().getEnergy(), 0.0001);
        assertEquals(2000.0, gas.getYtd().getProductionKg(), 0.0001);
        assertEquals(0.85, gas.getYtd().getActual(), 0.000001);
        assertEquals(0.55, gas.getYtd().getTarget(), 0.000001);
        assertEquals("OVER_TARGET", gas.getYtd().getStatus());

        assertEquals(1, response.getGasCategories().size());
        KpiValueResponse gasCategoryRow = response.getGasCategories().get(0);
        assertEquals("Gas boiler", gasCategoryRow.getName());
        assertEquals("kWh/kg", gasCategoryRow.getUnit());
        assertEquals(500.0, gasCategoryRow.getMonth().getEnergy(), 0.0001);
        assertEquals(0.5, gasCategoryRow.getMonth().getActual(), 0.000001);
        assertEquals(0.85, gasCategoryRow.getYtd().getActual(), 0.000001);
    }
}
