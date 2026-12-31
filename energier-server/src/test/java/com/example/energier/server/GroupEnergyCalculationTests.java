package com.example.energier.server;

import com.example.energier.server.model.request.GroupEnergyCalculationConfig;
import com.example.energier.server.model.request.GroupEnergyCalculationConfig.*;
import com.example.energier.server.persistence.*;
import com.example.energier.server.repository.*;
import com.example.energier.server.service.GroupEnergyCalculationService;
import com.example.energier.server.service.KpiService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.config.import=optional:file:./no-group-energy-qa-secrets.yml",
        "spring.datasource.url=jdbc:h2:mem:group-energy-tests;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect", "spring.jpa.database=H2",
        "spring.jpa.properties.hibernate.default_schema=public", "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces=false",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class GroupEnergyCalculationTests {
    @Autowired GroupEnergyCalculationService calculation;
    @Autowired CompanyRepository companies;
    @Autowired GroupNodeRepository groups;
    @Autowired GroupMemberRepository members;
    @Autowired ElectricMeterRepository meters;
    @Autowired ElectricMeterEnergyReadingRepository readings;
    @Autowired ElectricMeterEnergyUsageDataRepository usages;
    @Autowired SolarPanelRepository panels;
    @Autowired SolarReadingRepository solarReadings;
    @Autowired ObjectMapper json;
    @Autowired KpiService kpiService;
    @Autowired ProductGroupRepository productGroups;
    @Autowired ProductRepository products;
    @Autowired ProductionRecordRepository productionRecords;
    @Autowired KpiCategoryRepository categories;
    @Autowired KpiCategoryMeterRepository categoryMeters;
    Company company;
    GroupNode group;
    ElectricMeter fridge;
    List<SolarPanel> inverters;
    final LocalDate from = LocalDate.of(2026, 12, 8), to = from.plusDays(1);

    @BeforeEach void setup() {
        company = companies.save(Company.builder().name("Markeli QA").code(UUID.randomUUID().toString()).createdOn(Instant.now()).build());
        group = groups.save(GroupNode.builder().company(company).module(GroupModule.ELECTRIC).name("Хладилни камери").createdOn(Instant.now()).build());
        fridge = meters.save(ElectricMeter.builder().company(company).name("Hladilnici").edgeId("qa-edge").edgeMeterId(4)
                .address(4).manufacturer("QA").model("PAC").active(true).createdOn(Instant.now()).build());
        members.save(GroupMember.builder().group(group).memberId(fridge.getId()).createdOn(Instant.now()).build());
        reading("2026-12-07T10:00:00Z", 100000, 5000, 10000, 2000);
        reading("2026-12-08T10:00:00Z", 120000, 10000, 17000, 5000);
        inverters = new ArrayList<>();
        int[] com = {13, 15, 16};
        for (int port : com) inverters.add(panels.save(SolarPanel.builder().company(company).name("Inverter(COM1-" + port + ")")
                .unit("kW").status("generating").capacity(100).createdOn(Instant.now()).build()));
        solar(inverters.get(0), 100000, "Wh");
        solar(inverters.get(1), 200, "kWh");
        solar(inverters.get(2), 0.3, "MWh");
    }

    private ElectricMeterEnergyReading reading(String time, double in1, double in2, double out1, double out2) {
        return readings.save(ElectricMeterEnergyReading.builder().meter(fridge).createdOn(Instant.parse(time))
                .totalActiveEnergyImportTariff1(in1).totalActiveEnergyImportTariff2(in2)
                .totalActiveEnergyExportTariff1(out1).totalActiveEnergyExportTariff2(out2).build());
    }
    private void solar(SolarPanel panel, double value, String unit) {
        solarReadings.save(SolarReading.builder().panel(panel).powerOutput(value).unit(unit)
                .recordedOn(Instant.parse("2026-12-08T10:00:00Z")).createdOn(Instant.now()).build());
    }
    private GroupEnergyCalculationConfig formula(boolean enabled) {
        List<Term> terms = new ArrayList<>();
        for (SolarPanel inverter : inverters) terms.add(new Term(Source.SOLAR_YIELD, inverter.getId(), Operation.ADD));
        terms.add(new Term(Source.ACTIVE_IMPORT, fridge.getId(), Operation.ADD));
        terms.add(new Term(Source.ACTIVE_EXPORT, fridge.getId(), Operation.SUBTRACT));
        return new GroupEnergyCalculationConfig(enabled, terms);
    }
    private com.example.energier.server.model.responce.GroupEnergyCalculationResponse result() {
        return calculation.calculate(company.getId(), group.getId(), from, to, "Europe/Sofia");
    }

    @Test void featureIsOffByDefaultAndCannotBeInferredFromNames() {
        assertFalse(calculation.settings(company.getId(), group.getId()).config().enabled());
        assertEquals("DISABLED", result().status());
        assertNull(result().totalKwh());
    }

    @Test void markeliFormulaUsesPeriodConsumptionBothTariffsAndEnergyUnitsExactlyOnce() {
        long readingCount = readings.count(), membershipCount = members.count();
        calculation.save(company.getId(), group.getId(), formula(true));
        var result = result();
        assertEquals("COMPLETE", result.status());
        assertEquals(615.0, result.totalKwh(), 1e-8, "100 + 200 + 300 + 25 - 10");
        assertEquals(5, result.components().size());
        assertEquals(25.0, result.components().get(3).kwh());
        assertEquals(-10.0, result.components().get(4).contributionKwh());
        assertEquals(615.0, result.daily().get(0).kwh(), 1e-8);
        assertEquals(readingCount, readings.count());
        assertEquals(membershipCount, members.count());
        assertEquals(0, usages.count(), "calculation must not rewrite usage or raw readings");
    }

    @Test void coefficientIsAppliedToElectricImportAndExportOnceNotToSolar() {
        fridge.setCoefficient(2.0);
        calculation.save(company.getId(), group.getId(), formula(true));
        assertEquals(630.0, result().totalKwh(), 1e-8);
    }

    @Test void disablingRetainsDraftButRestoresDisabledModeAndDoesNotAffectOtherGroups() {
        var other = groups.save(GroupNode.builder().company(company).module(GroupModule.ELECTRIC).name("Other").createdOn(Instant.now()).build());
        calculation.save(company.getId(), group.getId(), formula(true));
        calculation.save(company.getId(), group.getId(), formula(false));
        assertEquals("DISABLED", result().status());
        assertEquals(5, calculation.settings(company.getId(), group.getId()).config().terms().size());
        assertFalse(calculation.settings(company.getId(), other.getId()).config().enabled());
    }

    @Test void noSolarYieldsOrMissingDaysNeverBecomeZerosOrAFalseCompleteTotal() {
        calculation.save(company.getId(), group.getId(), formula(true));
        var wider = calculation.calculate(company.getId(), group.getId(), from.minusDays(1), to, "Europe/Sofia");
        assertEquals("INCOMPLETE", wider.status());
        assertEquals(615.0, wider.totalKwh(), 1e-8, "partial components stay visible with an explicit warning");
        assertNull(wider.daily().get(0).kwh());
        solarReadings.deleteAllByPanel_Id(inverters.get(0).getId());
        solar(inverters.get(0), 999999, "kW");
        assertEquals("INCOMPLETE", result().status());
        assertNull(result().components().get(0).kwh(), "power cannot be used as energy");
        assertNull(result().totalKwh());
    }

    @Test void measuredZeroAndNegativeFinalResultsAreNotHidden() {
        var terms = List.of(new Term(Source.ACTIVE_EXPORT, fridge.getId(), Operation.SUBTRACT));
        calculation.save(company.getId(), group.getId(), new GroupEnergyCalculationConfig(true, terms));
        assertEquals(-10.0, result().totalKwh());
        var current = readings.findFirstByMeter_IdOrderByCreatedOnDesc(fridge.getId()).orElseThrow();
        current.setTotalActiveEnergyExportTariff1(10000); current.setTotalActiveEnergyExportTariff2(2000);
        assertEquals(0.0, result().totalKwh());
    }

    @Test void resultAlwaysEqualsDisplayedComponentsEvenWithoutAnOverlappingDay() {
        calculation.save(company.getId(), group.getId(), formula(true));
        for (SolarReading row : solarReadings.findByPanel_IdOrderByRecordedOnAsc(inverters.get(0).getId())) {
            row.setRecordedOn(Instant.parse("2026-12-09T10:00:00Z"));
            solarReadings.save(row);
        }
        for (int i = 1; i < inverters.size(); i++) {
            for (SolarReading row : solarReadings.findByPanel_IdOrderByRecordedOnAsc(inverters.get(i).getId())) {
                row.setRecordedOn(Instant.parse("2026-12-09T10:00:00Z"));
                solarReadings.save(row);
            }
        }
        solarReadings.flush();
        var separateDays = calculation.calculate(company.getId(), group.getId(), from, to.plusDays(1), "Europe/Sofia");
        assertEquals("INCOMPLETE", separateDays.status());
        assertEquals(615.0, separateDays.totalKwh(), 1e-8);
        assertTrue(separateDays.components().stream().allMatch(c -> c.kwh() != null));
        assertTrue(separateDays.daily().stream().allMatch(d -> d.kwh() == null));
    }

    @Test void counterResetAndArchivedSourcesInvalidateTheTotal() {
        calculation.save(company.getId(), group.getId(), formula(true));
        fridge.setArchived(true);
        assertNull(result().totalKwh());
        fridge.setArchived(false);
        readings.findFirstByMeter_IdOrderByCreatedOnDesc(fridge.getId()).orElseThrow().setTotalActiveEnergyImportTariff1(1);
        assertEquals("COUNTER_RESET", result().components().get(3).issue());
        assertNull(result().totalKwh());
    }

    @Test void tenantAndModuleIsolationAndDuplicateSourcesAreEnforced() {
        assertThrows(ResponseStatusException.class, () -> calculation.settings(-1, group.getId()));
        var water = groups.save(GroupNode.builder().company(company).module(GroupModule.WATER).name("Water").createdOn(Instant.now()).build());
        assertThrows(ResponseStatusException.class, () -> calculation.save(company.getId(), water.getId(), formula(true)));
        Company other = companies.save(Company.builder().name("Other").code(UUID.randomUUID().toString()).createdOn(Instant.now()).build());
        SolarPanel foreign = panels.save(SolarPanel.builder().company(other).name("Foreign").unit("kW").status("generating").createdOn(Instant.now()).build());
        assertThrows(ResponseStatusException.class, () -> calculation.save(company.getId(), group.getId(), new GroupEnergyCalculationConfig(true,
                List.of(new Term(Source.SOLAR_YIELD, foreign.getId(), Operation.ADD)))));
        Term duplicate = new Term(Source.ACTIVE_IMPORT, fridge.getId(), Operation.ADD);
        assertThrows(ResponseStatusException.class, () -> calculation.save(company.getId(), group.getId(), new GroupEnergyCalculationConfig(true, List.of(duplicate, duplicate))));
        assertThrows(ResponseStatusException.class, () -> calculation.save(company.getId(), group.getId(), new GroupEnergyCalculationConfig(true, List.of())));
    }

    @Test void dateBoundsTimeZoneAndArchivedGroupAreValidated() {
        assertThrows(ResponseStatusException.class, () -> calculation.calculate(company.getId(), group.getId(), from, from, "Europe/Sofia"));
        assertThrows(ResponseStatusException.class, () -> calculation.calculate(company.getId(), group.getId(), from, from.plusDays(367), "Europe/Sofia"));
        assertThrows(ResponseStatusException.class, () -> calculation.calculate(company.getId(), group.getId(), from, to, "invalid"));
        group.setArchived(true);
        assertThrows(ResponseStatusException.class, () -> calculation.save(company.getId(), group.getId(), formula(true)));
    }

    @Test void aMissingSourceCannotTrapAStoredFormulaInEnabledMode() {
        calculation.save(company.getId(), group.getId(), formula(true));
        SolarPanel removed = inverters.get(0);
        solarReadings.deleteAllByPanel_Id(removed.getId());
        panels.delete(removed); panels.flush();
        assertNull(result().totalKwh());
        calculation.save(company.getId(), group.getId(), formula(false));
        assertEquals("DISABLED", result().status());
    }

    @Test void kpiCategoryAndGroupKpiUseTheCorrectedFormulaAndDisplayNegativeResults() {
        Instant now = Instant.now();
        ProductGroup productGroup = productGroups.save(ProductGroup.builder().company(company)
                .name("Млечно-кисел продукт").color("#3b82f6").createdOn(now).build());
        Product product = products.save(Product.builder().company(company).group(productGroup)
                .name("Milk").unit("kilograms").archived(false).createdOn(now).build());
        productionRecords.save(ProductionRecord.builder().product(product).quantity(1000.0)
                .recordedOn(Instant.parse("2026-12-08T12:00:00Z")).createdOn(now).build());
        KpiCategory category = categories.save(KpiCategory.builder().company(company).code("cold-rooms")
                .name("Хладилни камери").unit("kWh/kg").kind("ELECTRICITY").archived(false).deleted(false)
                .createdOn(now).updatedOn(now).build());
        categoryMeters.save(KpiCategoryMeter.builder().category(category).meter(fridge).createdOn(now).build());

        calculation.save(company.getId(), group.getId(), formula(true));
        var response = kpiService.getEnergyKpis(company.getId(), 2026, 12);
        var categoryRow = response.getElectricityCategories().get(0);
        assertEquals(615.0, categoryRow.getMonth().getEnergy(), 1e-6);
        assertEquals(0.615, categoryRow.getMonth().getActual(), 1e-9);
        assertEquals(615.0, categoryRow.getYtd().getEnergy(), 1e-6);
        assertTrue(categoryRow.getWarnings().stream().anyMatch(w -> w.contains("corrected formula")));
        assertTrue(categoryRow.getWarnings().stream().anyMatch(w -> w.contains("partial data")));
        assertEquals(25.0, response.getElectricityMeters().get(0).getMonth().getEnergy(), 1e-6,
                "per-meter row keeps the raw active import");
        assertTrue(response.getElectricityMeters().get(0).getWarnings().stream()
                .anyMatch(w -> w.contains("raw active import")));

        var groupKpi = kpiService.getElectricGroupKpis(company.getId(), 2026, 12, null).get(0);
        assertEquals(615.0, groupKpi.getTotalEnergyKwh(), 1e-6);
        assertEquals(615.0, groupKpi.getCategories().get(0).getMonth().getEnergy(), 1e-6);
        assertEquals(0.615, groupKpi.getActual(), 1e-9);
        assertTrue(groupKpi.getWarnings().stream().anyMatch(w -> w.contains("corrected formula")));

        // Export dominates import + solar: the negative result must not be hidden or clamped.
        var latest = readings.findFirstByMeter_IdOrderByCreatedOnDesc(fridge.getId()).orElseThrow();
        latest.setTotalActiveEnergyExportTariff1(1_000_000);
        latest.setTotalActiveEnergyExportTariff2(500_000);
        readings.saveAndFlush(latest);
        var negative = kpiService.getEnergyKpis(company.getId(), 2026, 12).getElectricityCategories().get(0);
        assertEquals(-863.0, negative.getMonth().getEnergy(), 1e-6);
        assertEquals(-0.863, negative.getMonth().getActual(), 1e-9);
        assertTrue(negative.getWarnings().stream().anyMatch(w -> w.contains("negative")));
        var negativeGroup = kpiService.getElectricGroupKpis(company.getId(), 2026, 12, null).get(0);
        assertEquals(-863.0, negativeGroup.getTotalEnergyKwh(), 1e-6);
        assertEquals(-0.863, negativeGroup.getActual(), 1e-9);
    }

    @Test void datesRemainIsoStringsEvenWhenTheApplicationSerializesInstantsAsNumbers() throws Exception {
        calculation.save(company.getId(), group.getId(), formula(true));
        var response = json.readTree(json.writeValueAsString(result()));
        assertEquals("2026-12-08", response.get("from").asText());
        assertEquals("2026-12-09", response.get("to").asText());
        assertEquals("2026-12-08", response.get("daily").get(0).get("date").asText());
    }
}
