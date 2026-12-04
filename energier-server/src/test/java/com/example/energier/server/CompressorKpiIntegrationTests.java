package com.example.energier.server;

import com.example.energier.server.model.KpiCode;
import com.example.energier.server.model.request.CompressorKpiCategoryRequest;
import com.example.energier.server.model.request.CompressorKpiMeterRequest;
import com.example.energier.server.model.request.KpiTargetRequest;
import com.example.energier.server.persistence.*;
import com.example.energier.server.repository.*;
import com.example.energier.server.service.CompressorKpiService;
import com.example.energier.server.service.CompressorService;
import com.example.energier.server.service.KpiCategoryService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=jdbc:h2:mem:compressor-kpi;MODE=PostgreSQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.database=H2",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.default_schema=compressor_kpi",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
@Transactional
class CompressorKpiIntegrationTests {
    @Autowired CompanyRepository companies;
    @Autowired CompressorRepository compressors;
    @Autowired CompressorReadingRepository readings;
    @Autowired KpiCategoryRepository categories;
    @Autowired KpiCategoryCompressorRepository links;
    @Autowired KpiTargetRepository mainTargets;
    @Autowired KpiCategoryTargetRepository categoryTargets;
    @Autowired ElectricMeterRepository meters;
    @Autowired ElectricMeterEnergyReadingRepository energyReadings;
    @Autowired CompressorKpiService kpis;
    @Autowired CompressorService compressorService;
    @Autowired com.example.energier.server.service.KpiService energyKpis;
    @Autowired com.example.energier.server.service.KpiTargetService targetService;
    @Autowired KpiCategoryService electricityCategories;
    @Autowired EntityManager entityManager;

    private Instant january(int day) {
        return LocalDate.of(2026, 1, day).atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant();
    }

    private Compressor compressor(Company company, String name) {
        return compressors.save(Compressor.builder().company(company).name(name)
                .archived(false).createdOn(Instant.now()).build());
    }

    private void airReading(Compressor compressor, double quantity, int day) {
        readings.save(CompressorReading.builder().compressor(compressor).quantity(quantity)
                .recordedOn(january(day)).createdOn(Instant.now()).build());
    }

    private ElectricMeter meter(Company company, String name, boolean main) {
        return meters.save(ElectricMeter.builder().company(company).edgeId("air-edge")
                .edgeMeterId(main ? 1 : 2).address(main ? 1 : 2).name(name)
                .manufacturer("Siemens").model("PAC3120").active(true).main(main)
                .archived(false).createdOn(Instant.now()).build());
    }

    /** 100 kWh in January: cumulative counter goes 0 -> 100000 Wh. */
    private void energyReading(ElectricMeter meter, double kwh, int day) {
        energyReadings.save(ElectricMeterEnergyReading.builder().meter(meter)
                .totalActiveEnergyImportTariff1(kwh * 1000.0).createdOn(january(day)).build());
    }

    private CompressorKpiMeterRequest meterRequest(Integer meterId) {
        CompressorKpiMeterRequest request = new CompressorKpiMeterRequest();
        request.setMeterId(meterId);
        return request;
    }

    @Test
    void mainAndCategoryKpisCompareSelectedMeterIntensityToTargets() {
        Company company = companies.save(Company.builder().name("Air KPI")
                .code("air-kpi-" + System.nanoTime()).createdOn(Instant.now()).build());
        ElectricMeter main = meter(company, "Main meter", true);
        ElectricMeter specific = meter(company, "Compressor meter", false);
        energyReading(main, 0, 1);
        energyReading(main, 100, 2);
        energyReading(specific, 0, 1);
        energyReading(specific, 200, 2);

        Compressor first = compressor(company, "First");
        Compressor second = compressor(company, "Second");
        airReading(first, 100, 2);
        airReading(second, 200, 3);

        KpiCategory category = categories.save(KpiCategory.builder()
                .company(company).code("air-cat").name("Air category").unit("m³")
                .kind("COMPRESSED_AIR").compressorKpiEnabled(true).archived(false)
                .createdOn(Instant.now()).updatedOn(Instant.now()).build());
        links.save(KpiCategoryCompressor.builder().category(category).compressor(first).build());
        categoryTargets.save(KpiCategoryTarget.builder().category(category).year(2026).month(1)
                .targetValue(1.25).unit("kWh/m³").createdOn(Instant.now()).updatedOn(Instant.now()).build());
        mainTargets.save(KpiTarget.builder().company(company).code(KpiCode.COMPRESSED_AIR.name())
                .year(2026).month(1).targetValue(0.3).unit("kWh/m3")
                .createdOn(Instant.now()).updatedOn(Instant.now()).build());

        entityManager.flush();
        entityManager.clear();

        var response = kpis.getKpis(company.getId(), 2026, 1);
        assertEquals("kWh/m3", response.getUnit());
        var mainRow = response.getMain();
        assertEquals("kWh/m3", mainRow.getUnit());
        assertEquals(300, mainRow.getMonth().getAirM3(), 0.0001);
        assertEquals(0.3, mainRow.getMonth().getTarget(), 0.0001);
        assertEquals("OVER_TARGET", mainRow.getMonth().getStatus());
        assertEquals(0.033333, mainRow.getMonth().getDeviation(), 0.000001);
        assertEquals(11.11, mainRow.getMonth().getDeviationPercent(), 0.001);
        assertTrue(mainRow.isUsingMainMeter());
        assertNull(mainRow.getSelectedMeterId());
        assertEquals(main.getId(), mainRow.getElectricMeterId());
        assertEquals(100, mainRow.getMonth().getEnergyKwh(), 0.0001);
        assertEquals(100.0 / 300, mainRow.getMonth().getIntensityKwhPerM3(), 0.0001);

        var cat = response.getCategories().get(0);
        assertEquals(100, cat.getMonth().getAirM3(), 0.0001);
        assertEquals(1.25, cat.getMonth().getTarget(), 0.0001);
        assertEquals("UNDER_TARGET", cat.getMonth().getStatus());
        assertEquals(-0.25, cat.getMonth().getDeviation(), 0.0001);
        assertEquals(-20, cat.getMonth().getDeviationPercent(), 0.0001);
        assertEquals(100, cat.getMonth().getEnergyKwh(), 0.0001);
        assertEquals(1, cat.getMonth().getIntensityKwhPerM3(), 0.0001);
        assertEquals(List.of(first.getId()), cat.getCompressorIds());

        kpis.setCategoryMeter(company.getId(), category.getId(), meterRequest(specific.getId()));
        entityManager.flush();
        entityManager.clear();
        var specificCat = kpis.getKpis(company.getId(), 2026, 1).getCategories().get(0);
        assertEquals(specific.getId(), specificCat.getSelectedMeterId());
        assertEquals(200, specificCat.getMonth().getEnergyKwh(), 0.0001);
        assertEquals(2, specificCat.getMonth().getIntensityKwhPerM3(), 0.0001);
        assertEquals("OVER_TARGET", specificCat.getMonth().getStatus());
        assertEquals(0.75, specificCat.getMonth().getDeviation(), 0.0001);
        assertEquals(specific.getId(), kpis.getCategories(company.getId()).get(0)
                .getCompressorKpiElectricMeterId());

        assertTrue(electricityCategories.getAll(company.getId()).stream()
                .noneMatch(row -> row.getId().equals(category.getId())));
        assertTrue(energyKpis.getEnergyKpis(company.getId(), 2026, 1).getElectricityCategories().stream()
                .noneMatch(row -> category.getId().equals(row.getCategoryId())));
    }

    @Test
    void mainMeterCanChangeFromMainToSpecificAndBack() {
        Company company = companies.save(Company.builder().name("Air meter")
                .code("air-meter-" + System.nanoTime()).createdOn(Instant.now()).build());
        ElectricMeter main = meter(company, "Main", true);
        ElectricMeter specific = meter(company, "Specific", false);
        energyReading(main, 0, 1);
        energyReading(main, 90, 2);
        energyReading(specific, 0, 1);
        energyReading(specific, 180, 2);
        Compressor compressor = compressor(company, "One");
        airReading(compressor, 90, 2);

        kpis.setMainMeter(company.getId(), meterRequest(specific.getId()));
        entityManager.flush();
        entityManager.clear();
        var specificRow = kpis.getKpis(company.getId(), 2026, 1).getMain();
        assertEquals(specific.getId(), specificRow.getSelectedMeterId());
        assertEquals(180, specificRow.getMonth().getEnergyKwh(), 0.0001);
        assertEquals(2, specificRow.getMonth().getIntensityKwhPerM3(), 0.0001);

        kpis.setMainMeter(company.getId(), meterRequest(null));
        entityManager.flush();
        entityManager.clear();
        var mainRow = kpis.getKpis(company.getId(), 2026, 1).getMain();
        assertNull(mainRow.getSelectedMeterId());
        assertTrue(mainRow.isUsingMainMeter());
        assertEquals(main.getId(), mainRow.getElectricMeterId());
        assertEquals(90, mainRow.getMonth().getEnergyKwh(), 0.0001);
    }

    @Test
    void rejectsAnotherCompanysMeterAndKeepsPreviousSelection() {
        Company company = companies.save(Company.builder().name("Air security")
                .code("air-security-" + System.nanoTime()).createdOn(Instant.now()).build());
        Company other = companies.save(Company.builder().name("Other")
                .code("air-security-other-" + System.nanoTime()).createdOn(Instant.now()).build());
        meter(company, "Own", true);
        ElectricMeter foreign = meter(other, "Foreign", true);
        kpis.setMainMeter(company.getId(), meterRequest(null));
        var error = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> kpis.setMainMeter(company.getId(), meterRequest(foreign.getId())));
        assertEquals(400, error.getStatusCode().value());
        assertNull(kpis.getKpis(company.getId(), 2026, 1).getMain().getSelectedMeterId());
    }

    @Test
    void mainTargetEndpointAcceptsTheCompressedAirCode() {
        Company company = companies.save(Company.builder().name("Air target")
                .code("air-target-" + System.nanoTime()).createdOn(Instant.now()).build());
        Compressor compressor = compressor(company, "Targeted");
        ElectricMeter meter = meter(company, "Compressor room", true);
        energyReading(meter, 0, 1);
        energyReading(meter, 60, 2);
        airReading(compressor, 120, 2);
        targetService.upsertAll(company.getId(), List.of(KpiTargetRequest.builder()
                .code(KpiCode.COMPRESSED_AIR.name()).year(2026).month(1)
                .target(0.5).reason("Integration test").build()), "test");
        var row = kpis.getKpis(company.getId(), 2026, 1).getMain();
        assertEquals(0.5, row.getMonth().getTarget(), 0.0001);
        assertEquals("ON_TARGET", row.getMonth().getStatus());
    }

    @Test
    void noMeterOrNoTargetHasExplicitNullableValues() {
        Company company = companies.save(Company.builder().name("Air states")
                .code("air-states-" + System.nanoTime()).createdOn(Instant.now()).build());
        Compressor compressor = compressor(company, "Only");
        var empty = kpis.getKpis(company.getId(), 2026, 1).getMain();
        assertEquals("NO_DATA", empty.getMonth().getStatus());
        assertNull(empty.getMonth().getIntensityKwhPerM3());
        assertNull(empty.getElectricMeterId());

        CompressorKpiCategoryRequest request = new CompressorKpiCategoryRequest();
        request.setName("No target");
        request.setCompressorIds(List.of(compressor.getId()));
        var created = kpis.createCategory(company.getId(), request, "test");
        airReading(compressor, 40, 2);
        entityManager.flush();
        entityManager.clear();
        var row = kpis.getKpis(company.getId(), 2026, 1).getCategories().get(0);
        assertEquals(40, row.getMonth().getAirM3(), 0.0001);
        assertNull(row.getMonth().getTarget());
        assertEquals("NO_DATA", row.getMonth().getStatus());
        assertNull(row.getMonth().getIntensityKwhPerM3());
        assertNull(row.getMonth().getDeviationPercent());
        assertNotNull(created.getId());
    }

    @Test
    void legacyVolumeTargetsAreNotRelabelledAsIntensity() {
        Company company = companies.save(Company.builder().name("Legacy air targets")
                .code("air-legacy-" + System.nanoTime()).createdOn(Instant.now()).build());
        ElectricMeter meter = meter(company, "Compressor room", true);
        energyReading(meter, 0, 1);
        energyReading(meter, 20, 2);
        Compressor compressor = compressor(company, "Legacy");
        airReading(compressor, 100, 2);
        mainTargets.save(KpiTarget.builder().company(company).code(KpiCode.COMPRESSED_AIR.name())
                .year(2026).month(1).targetValue(500).unit("m3")
                .createdOn(Instant.now()).updatedOn(Instant.now()).build());
        KpiCategory category = categories.save(KpiCategory.builder()
                .company(company).code("legacy").name("Legacy").unit("m3")
                .kind("COMPRESSED_AIR").archived(false)
                .createdOn(Instant.now()).updatedOn(Instant.now()).build());
        links.save(KpiCategoryCompressor.builder().category(category).compressor(compressor).build());
        categoryTargets.save(KpiCategoryTarget.builder().category(category).year(2026).month(1)
                .targetValue(500).unit("m³").createdOn(Instant.now()).updatedOn(Instant.now()).build());

        var response = kpis.getKpis(company.getId(), 2026, 1);
        for (var row : List.of(response.getMain(), response.getCategories().get(0))) {
            assertEquals(0.2, row.getMonth().getIntensityKwhPerM3(), 0.0001);
            assertNull(row.getMonth().getTarget());
            assertNull(row.getMonth().getDeviation());
            assertEquals("NO_TARGET", row.getMonth().getStatus());
        }
        assertEquals("m3", mainTargets.findByCompany_IdAndCodeAndYearAndMonth(
                company.getId(), KpiCode.COMPRESSED_AIR.name(), 2026, 1).orElseThrow().getUnit());
        assertEquals("m³", categoryTargets.findByCategory_IdAndYearAndMonth(
                category.getId(), 2026, 1).orElseThrow().getUnit());
    }

    @Test
    void monthlyAndYtdUseEnergyDividedByAirForTheSamePeriod() {
        Company company = companies.save(Company.builder().name("Air periods")
                .code("air-periods-" + System.nanoTime()).createdOn(Instant.now()).build());
        ElectricMeter meter = meter(company, "Compressor room", true);
        energyReading(meter, 0, 1);
        energyReading(meter, 90, 2);
        Compressor compressor = compressor(company, "Periods");
        airReading(compressor, 90, 2);
        Instant february = LocalDate.of(2026, 2, 2).atTime(12, 0)
                .atZone(ZoneId.systemDefault()).toInstant();
        energyReadings.save(ElectricMeterEnergyReading.builder().meter(meter)
                .totalActiveEnergyImportTariff1(150000.0).createdOn(february).build());
        readings.save(CompressorReading.builder().compressor(compressor).quantity(30)
                .recordedOn(february).createdOn(Instant.now()).build());

        var row = kpis.getKpis(company.getId(), 2026, 2).getMain();
        assertEquals(60, row.getMonth().getEnergyKwh(), 0.0001);
        assertEquals(2, row.getMonth().getIntensityKwhPerM3(), 0.0001);
        assertEquals(1, row.getMonthly().get(0).getValue().getIntensityKwhPerM3(), 0.0001);
        assertEquals(2, row.getMonthly().get(1).getValue().getIntensityKwhPerM3(), 0.0001);
        assertEquals(150.0 / 120, row.getYtd().getIntensityKwhPerM3(), 0.0001);
        assertEquals("NO_TARGET", row.getMonth().getStatus());
    }

    @Test
    void zeroAirOrMissingElectricityDoesNotProduceAnIntensity() {
        Company company = companies.save(Company.builder().name("Air missing data")
                .code("air-missing-" + System.nanoTime()).createdOn(Instant.now()).build());
        ElectricMeter meter = meter(company, "Compressor room", true);
        Compressor compressor = compressor(company, "Missing data");
        airReading(compressor, 100, 2);
        var missing = kpis.getKpis(company.getId(), 2026, 1).getMain();
        assertNull(missing.getMonth().getIntensityKwhPerM3());
        assertEquals("NO_DATA", missing.getMonth().getStatus());

        energyReading(meter, 0, 1);
        energyReading(meter, 0, 2);
        var zero = kpis.getKpis(company.getId(), 2026, 1).getMain();
        assertEquals(0, zero.getMonth().getIntensityKwhPerM3(), 0.0001);

        airReading(compressor, -100, 3);
        var noAir = kpis.getKpis(company.getId(), 2026, 1).getMain();
        assertNull(noAir.getMonth().getIntensityKwhPerM3());
        assertNull(noAir.getMonth().getDeviation());
        assertEquals("NO_DATA", noAir.getMonth().getStatus());
    }

    @Test
    void categoryCrudValidatesCompanyAndDeduplicatesCompressors() {
        Company company = companies.save(Company.builder().name("Air CRUD")
                .code("air-crud-" + System.nanoTime()).createdOn(Instant.now()).build());
        Company other = companies.save(Company.builder().name("Other")
                .code("air-other-" + System.nanoTime()).createdOn(Instant.now()).build());
        Compressor own = compressor(company, "Own");
        Compressor foreign = compressor(other, "Foreign");
        CompressorKpiCategoryRequest request = new CompressorKpiCategoryRequest();
        request.setName("Compressors");
        request.setCompressorIds(List.of(own.getId(), own.getId()));
        var created = kpis.createCategory(company.getId(), request, "test");
        assertEquals(List.of(own.getId()), created.getCompressorIds());

        request.setCompressorIds(List.of(foreign.getId()));
        var error = assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> kpis.updateCategory(company.getId(), created.getId(), request, "test"));
        assertEquals(400, error.getStatusCode().value());

        request.setCompressorIds(null);
        kpis.archiveCategory(company.getId(), created.getId());
        assertTrue(kpis.getCategories(company.getId()).stream()
                .filter(row -> row.getId().equals(created.getId())).findFirst().orElseThrow().isArchived());
        assertTrue(kpis.getKpis(company.getId(), 2026, 1).getCategories().isEmpty());

        compressorService.delete(company.getId(), own.getId());
        assertTrue(links.findAllByCategory_IdOrderByIdAsc(created.getId()).isEmpty());
    }
}
