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
    void mainAndCategoryIntensityUseSelectedMetersAndAirTargetsStaySeparate() {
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
                .targetValue(500).unit("m³").createdOn(Instant.now()).updatedOn(Instant.now()).build());
        mainTargets.save(KpiTarget.builder().company(company).code(KpiCode.COMPRESSED_AIR.name())
                .year(2026).month(1).targetValue(250).unit("m³")
                .createdOn(Instant.now()).updatedOn(Instant.now()).build());

        entityManager.flush();
        entityManager.clear();

        var response = kpis.getKpis(company.getId(), 2026, 1);
        var mainRow = response.getMain();
        assertEquals(300, mainRow.getMonth().getAirM3(), 0.0001);
        assertEquals(250, mainRow.getMonth().getTarget(), 0.0001);
        assertEquals("ON_TARGET", mainRow.getMonth().getStatus());
        assertTrue(mainRow.isUsingMainMeter());
        assertNull(mainRow.getSelectedMeterId());
        assertEquals(main.getId(), mainRow.getElectricMeterId());
        assertEquals(100, mainRow.getMonth().getEnergyKwh(), 0.0001);
        assertEquals(100.0 / 300, mainRow.getMonth().getIntensityKwhPerM3(), 0.0001);

        var cat = response.getCategories().get(0);
        assertEquals(100, cat.getMonth().getAirM3(), 0.0001);
        assertEquals(500, cat.getMonth().getTarget(), 0.0001);
        assertEquals("BELOW_TARGET", cat.getMonth().getStatus());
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
        airReading(compressor, 120, 2);
        targetService.upsertAll(company.getId(), List.of(KpiTargetRequest.builder()
                .code(KpiCode.COMPRESSED_AIR.name()).year(2026).month(1)
                .target(100.0).unit("m³").reason("Integration test").build()), "test");
        var row = kpis.getKpis(company.getId(), 2026, 1).getMain();
        assertEquals(100, row.getMonth().getTarget(), 0.0001);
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
        assertEquals("NO_TARGET", row.getMonth().getStatus());
        assertNull(row.getMonth().getDeviationPercent());
        assertNotNull(created.getId());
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
