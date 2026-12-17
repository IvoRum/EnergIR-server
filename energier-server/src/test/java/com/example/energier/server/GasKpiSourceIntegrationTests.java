package com.example.energier.server;

import com.example.energier.server.model.request.CreateKpiCategoryRequest;
import com.example.energier.server.model.request.UpdateKpiCategoryRequest;
import com.example.energier.server.model.responce.KpiCategoryResponse;
import com.example.energier.server.model.responce.KpiValueResponse;
import com.example.energier.server.persistence.*;
import com.example.energier.server.repository.*;
import com.example.energier.server.service.KpiCategoryService;
import com.example.energier.server.service.KpiService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:gas-kpi-sources;MODE=PostgreSQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class GasKpiSourceIntegrationTests {
    @Autowired private KpiCategoryService categories;
    @Autowired private KpiService kpis;
    @Autowired private CompanyRepository companies;
    @Autowired private GasMeterRepository meters;
    @Autowired private GasReadingRepository readings;
    @Autowired private GroupNodeRepository groups;
    @Autowired private GroupMemberRepository members;
    @Autowired private ProductRepository products;
    @Autowired private ProductGroupRepository productGroups;
    @Autowired private GasGroupRepository legacyGasGroups;
    @Autowired private ProductionRecordRepository production;
    @Autowired private UtilityCostRepository prices;
    @Autowired private EntityManager em;

    private Company company;
    private GasMeter main;
    private final Instant now = Instant.now();

    @BeforeEach
    void fixture() {
        company = companies.save(Company.builder().name("Gas KPI source QA")
                .code("gas-source-" + System.nanoTime()).createdOn(now).build());
        main = meter("Main", "cubic_meters", false);
        reading(main, 100, "2026-01-15T12:00:00Z");
        reading(main, 50, "2026-02-15T12:00:00Z");
        Product product = products.save(Product.builder().company(company).name("Product")
                .unit("kilograms").archived(false).createdOn(now).build());
        for (int month : List.of(1, 2)) {
            production.save(ProductionRecord.builder().product(product).quantity(1000)
                    .recordedOn(Instant.parse("2026-0" + month + "-15T12:00:00Z")).createdOn(now).build());
            prices.save(UtilityCost.builder().company(company).type("gas").year(2026).month(month)
                    .unit("kWh").unitPrice(BigDecimal.ONE).heatValue(month == 1 ? 10.0 : 12.0)
                    .createdOn(now).updatedOn(now).build());
        }
    }

    private GasMeter meter(String name, String unit, boolean archived) {
        return meters.save(GasMeter.builder().company(company).name(name).unit(unit)
                .status("active").currentValue(0).archived(archived).createdOn(now).build());
    }

    private void reading(GasMeter meter, double value, String date) {
        readings.save(GasReading.builder().meter(meter).value(value)
                .recordedOn(Instant.parse(date)).createdOn(now).build());
    }

    private GroupNode group(String name, double coefficient) {
        return groups.save(GroupNode.builder().company(company).module(GroupModule.GAS)
                .name(name).gasCoefficient(coefficient).archived(false).createdOn(now).build());
    }

    private void member(GroupNode group, GasMeter meter) {
        members.save(GroupMember.builder().group(group).memberId(meter.getId()).createdOn(now).build());
    }

    private KpiValueResponse value(Long categoryId) {
        return kpis.getEnergyKpis(company.getId(), 2026, 2).getGasCategories().stream()
                .filter(row -> row.getCategoryId().equals(categoryId)).findFirst().orElseThrow();
    }

    @Test
    void coefficientUsesExplicitMeterAndMonthlyHeatValuesWithoutChangingCompanyTotal() {
        GasMeter unrelated = meter("Submeter", "cubic_meters", false);
        reading(unrelated, 999, "2026-01-15T12:00:00Z");
        KpiCategoryResponse category = categories.create(company.getId(), CreateKpiCategoryRequest.builder()
                .name("30 percent").kind("GAS").gasSource("COEFFICIENT")
                .gasMeterIds(List.of(main.getId())).gasCoefficient(0.3).build(), "test");
        em.flush();
        em.clear();
        KpiCategoryResponse saved = categories.getById(company.getId(), category.getId());
        assertEquals("COEFFICIENT", saved.getGasSource());
        assertEquals(0.3, saved.getGasCoefficient());
        KpiValueResponse row = value(category.getId());
        assertEquals(300.0, row.getMonthly().get(0).getValue().getEnergy());
        assertEquals(180.0, row.getMonth().getEnergy());
        assertEquals(480.0, row.getYtd().getEnergy());
        assertEquals(0.24, row.getYtd().getActual());
        assertEquals(1, row.getMeterCount());
        assertEquals(11590.0, kpis.getEnergyKpis(company.getId(), 2026, 2).getGas().getYtd().getEnergy());
    }

    @Test
    void groupSourcesApplyEachGroupCoefficientOnceAndUseDirectActiveMembers() {
        GroupNode a = group("30 percent", 0.3);
        GroupNode b = group("70 percent", 0.7);
        member(a, main);
        member(b, main);
        GasMeter archived = meter("Archived", "cubic_meters", true);
        reading(archived, 99999, "2026-01-15T12:00:00Z");
        member(a, archived);
        GroupNode child = group("Child", 5);
        child.setParent(a);
        GasMeter childMeter = meter("Child meter", "cubic_meters", false);
        reading(childMeter, 99999, "2026-01-15T12:00:00Z");
        member(child, childMeter);
        KpiCategoryResponse category = categories.create(company.getId(), CreateKpiCategoryRequest.builder()
                .name("Groups").kind("GAS").gasSource("GROUPS")
                .gasGroupIds(List.of(a.getId(), b.getId(), a.getId())).build(), "test");
        assertEquals(List.of(a.getId(), b.getId()), category.getGasGroupIds());
        assertTrue(category.getGasMeterIds().isEmpty());
        KpiValueResponse row = value(category.getId());
        assertEquals(1000.0, row.getMonthly().get(0).getValue().getEnergy());
        assertEquals(600.0, row.getMonth().getEnergy());
        assertEquals(1600.0, row.getYtd().getEnergy());
        assertEquals(1, row.getMeterCount(), "Shared meter is counted once, but allocated separately per group");
        a.setGasCoefficient(0.1);
        assertEquals(1280.0, value(category.getId()).getYtd().getEnergy());
        b.setArchived(true);
        assertEquals(160.0, value(category.getId()).getYtd().getEnergy());
    }

    @Test
    void changingSourceClearsOldAssignmentsAndLegacyMeterModeStillWorks() {
        KpiCategoryResponse category = categories.create(company.getId(), CreateKpiCategoryRequest.builder()
                .name("Legacy meters").kind("GAS").gasMeterIds(List.of(main.getId())).build(), "test");
        assertEquals("METERS", category.getGasSource());
        assertEquals(1600.0, value(category.getId()).getYtd().getEnergy());
        GroupNode group = group("Half", 0.5);
        member(group, main);
        for (int i = 0; i < 2; i++) {
            KpiCategoryResponse updated = categories.update(company.getId(), category.getId(), UpdateKpiCategoryRequest.builder()
                    .gasSource("GROUPS").gasGroupIds(List.of(group.getId())).build(), "test");
            assertTrue(updated.getGasMeterIds().isEmpty());
            assertEquals(800.0, value(category.getId()).getYtd().getEnergy());
        }
        KpiCategoryResponse updated = categories.update(company.getId(), category.getId(), UpdateKpiCategoryRequest.builder()
                .gasSource("COEFFICIENT").gasMeterIds(List.of(main.getId())).gasCoefficient(0.2).build(), "test");
        assertTrue(updated.getGasGroupIds().isEmpty());
        assertEquals(320.0, value(category.getId()).getYtd().getEnergy());
        categories.update(company.getId(), category.getId(), UpdateKpiCategoryRequest.builder().name("Renamed").build(), "test");
        assertEquals(320.0, value(category.getId()).getYtd().getEnergy());
        categories.update(company.getId(), category.getId(), UpdateKpiCategoryRequest.builder().gasSource("METERS").build(), "test");
        assertEquals(1600.0, value(category.getId()).getYtd().getEnergy());
    }

    @Test
    void groupSourceNormalizesVolumeAndKeepsTheSelectedProductionDenominatorOnEdit() {
        GasGroup legacy = legacyGasGroups.save(GasGroup.builder().company(company).name("Legacy gas group")
                .color("#f97316").createdOn(now).build());
        GroupNode node = group("Legacy gas group", 0.5);
        GasMeter feet = meter("Cubic feet", "cubic_feet", false);
        feet.setGroup(legacy);
        reading(feet, 1 / 0.028316846592, "2026-01-15T12:00:00Z");
        ProductGroup productGroup = productGroups.save(ProductGroup.builder().company(company)
                .name("Selected production").color("#f97316").createdOn(now).build());
        Product product = products.save(Product.builder().company(company).group(productGroup)
                .name("Selected product").unit("kilograms").archived(false).createdOn(now).build());
        production.save(ProductionRecord.builder().product(product).quantity(100)
                .recordedOn(Instant.parse("2026-01-15T12:00:00Z")).createdOn(now).build());
        KpiCategoryResponse category = categories.create(company.getId(), CreateKpiCategoryRequest.builder()
                .name("Group with production").kind("GAS").gasSource("GROUPS")
                .gasGroupIds(List.of(node.getId())).productionGroupIds(List.of(productGroup.getId())).build(), "test");
        assertEquals(5.0, value(category.getId()).getYtd().getEnergy());
        assertEquals(100.0, value(category.getId()).getYtd().getProductionKg());
        assertEquals(0.05, value(category.getId()).getYtd().getActual());
        categories.update(company.getId(), category.getId(), UpdateKpiCategoryRequest.builder()
                .gasSource("GROUPS").gasGroupIds(List.of(node.getId()))
                .productionGroupIds(List.of(productGroup.getId())).build(), "test");
        em.flush();
        em.clear();
        assertEquals(0.05, value(category.getId()).getYtd().getActual());
    }

    @Test
    void emptyReadingsAreNotZeroButRecordedZeroIsValid() {
        GasMeter empty = meter("Empty", "cubic_meters", false);
        KpiCategoryResponse category = categories.create(company.getId(), CreateKpiCategoryRequest.builder()
                .name("Empty").kind("GAS").gasSource("COEFFICIENT")
                .gasMeterIds(List.of(empty.getId())).gasCoefficient(0.5).build(), "test");
        assertEquals("NO_DATA", value(category.getId()).getMonth().getStatus());
        assertNull(value(category.getId()).getMonth().getActual());
        reading(empty, 0, "2026-02-15T12:00:00Z");
        assertEquals(0.0, value(category.getId()).getMonth().getActual());
        empty.setArchived(true);
        assertEquals("NO_DATA", value(category.getId()).getMonth().getStatus());
    }

    @Test
    void rejectsInvalidSourcesCoefficientsAndMissingReferenceMeters() {
        for (double coefficient : List.of(0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertEquals(400, assertThrows(ResponseStatusException.class, () -> categories.create(company.getId(),
                    CreateKpiCategoryRequest.builder().name("Invalid").kind("GAS").gasSource("COEFFICIENT")
                            .gasMeterIds(List.of(main.getId())).gasCoefficient(coefficient).build(), "test")).getStatusCode().value());
        }
        assertThrows(ResponseStatusException.class, () -> categories.create(company.getId(),
                CreateKpiCategoryRequest.builder().name("Missing meter").kind("GAS").gasSource("COEFFICIENT")
                        .gasCoefficient(0.3).build(), "test"));
        assertThrows(ResponseStatusException.class, () -> categories.create(company.getId(),
                CreateKpiCategoryRequest.builder().name("Missing group").kind("GAS").gasSource("GROUPS").build(), "test"));
        assertThrows(ResponseStatusException.class, () -> categories.create(company.getId(),
                CreateKpiCategoryRequest.builder().name("Invalid source").kind("GAS").gasSource("OTHER").build(), "test"));
    }

    @Test
    void groupAndMeterSelectionsAreCompanyScopedAndGasOnly() {
        Company other = companies.save(Company.builder().name("Other").code("other-" + System.nanoTime()).createdOn(now).build());
        GroupNode foreign = groups.save(GroupNode.builder().company(other).module(GroupModule.GAS)
                .name("Foreign").archived(false).createdOn(now).build());
        GroupNode wrongModule = groups.save(GroupNode.builder().company(company).module(GroupModule.ELECTRIC)
                .name("Electric").archived(false).createdOn(now).build());
        GroupNode archived = group("Archived", 1);
        archived.setArchived(true);
        for (GroupNode invalid : List.of(foreign, wrongModule, archived)) {
            assertThrows(ResponseStatusException.class, () -> categories.create(company.getId(),
                    CreateKpiCategoryRequest.builder().name("Invalid group").kind("GAS").gasSource("GROUPS")
                            .gasGroupIds(List.of(invalid.getId())).build(), "test"));
        }
        GasMeter foreignMeter = meters.save(GasMeter.builder().company(other).name("Foreign meter")
                .unit("cubic_meters").status("active").createdOn(now).build());
        assertThrows(ResponseStatusException.class, () -> categories.create(company.getId(),
                CreateKpiCategoryRequest.builder().name("Foreign meter").kind("GAS").gasSource("COEFFICIENT")
                        .gasMeterIds(List.of(foreignMeter.getId())).gasCoefficient(1.0).build(), "test"));
    }
}
