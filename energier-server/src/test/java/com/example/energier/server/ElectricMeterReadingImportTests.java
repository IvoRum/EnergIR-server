package com.example.energier.server;

import com.example.energier.server.model.request.ImportElectricMeterReadingsRequest;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.ElectricMeterEnergyReadingRepository;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.service.ElectricMeterEnergyUsageService;
import com.example.energier.server.service.ElectricMeterReadingImportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.config.import=optional:file:./no-meter-qa-secrets.yml",
        "spring.datasource.url=jdbc:h2:mem:meter-import-tests;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect", "spring.jpa.database=H2",
        "spring.jpa.properties.hibernate.default_schema=public", "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces=false",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
class ElectricMeterReadingImportTests {

    @Autowired ElectricMeterReadingImportService imports;
    @Autowired CompanyRepository companies;
    @Autowired ElectricMeterRepository meters;
    @Autowired ElectricMeterEnergyReadingRepository readings;
    @Autowired ElectricMeterEnergyUsageService usage;

    private Company company(String code) {
        return companies.save(Company.builder().name("Markeli QA " + code).code(code).createdOn(Instant.now()).build());
    }

    private int nextEdgeMeter = 1;

    private ElectricMeter meter(Company company, String name) {
        return meters.save(ElectricMeter.builder()
                .company(company).edgeId("qa-" + company.getCode()).edgeMeterId(nextEdgeMeter++)
                .address(1).name(name).manufacturer("QA").model("Sentron PAC3200")
                .active(true).main(false).archived(false).createdOn(Instant.now()).build());
    }

    private ImportElectricMeterReadingsRequest.Row row(String name, String timestamp, double active) {
        ImportElectricMeterReadingsRequest.Row row = new ImportElectricMeterReadingsRequest.Row();
        row.setMeterName(name); row.setTimestamp(timestamp); row.setActiveImport(active);
        row.setActiveExport(1.0); row.setReactiveImport(2.0); row.setReactiveExport(3.0); row.setApparent(4.0);
        row.setSourceSheet("Sheet1"); row.setSourceRow(2);
        return row;
    }

    private ImportElectricMeterReadingsRequest request(String fileName, List<ImportElectricMeterReadingsRequest.Row> rows) {
        ImportElectricMeterReadingsRequest request = new ImportElectricMeterReadingsRequest();
        request.setFileName(fileName); request.setReadings(rows); return request;
    }

    @Test void appendsAbsoluteCountersAtOldSofiaTimestampsAndRecomputesUsage() {
        Company company = company("METER-OLD");
        ElectricMeter meter = meter(company, "TBA 8");
        var response = imports.importReadings(company.getId(), request("output_markeli_09_26(1).xlsx", List.of(
                row("TBA 8", "2026-09-14T11:35:55.213032", 174402112.17877364),
                row("TBA 8", "2026-09-14T12:35:55.213032", 174402212.17877364))));
        assertEquals(2, response.importedCount());
        assertEquals(0, response.skippedCount());
        List<ElectricMeterEnergyReading> stored = readings.findByMeter_IdOrderByCreatedOnAsc(meter.getId());
        assertEquals(2, stored.size());
        assertEquals(Instant.parse("2026-09-14T08:35:55.213032Z"), stored.get(0).getCreatedOn());
        assertEquals(174402112.17877364, stored.get(0).getTotalActiveEnergyImportTariff1());
        assertEquals(0, usage.getOrCompute(stored.get(0)).getTotalActiveEnergyImportTariff1());
        assertEquals(100, usage.getOrCompute(stored.get(1)).getTotalActiveEnergyImportTariff1(), 0.000001);
        assertEquals(1, response.matchedMeters().size());
        assertEquals("TBA 8", response.matchedMeters().get(0).name());
    }

    @Test void repeatedImportSkipsIdenticalRowsAndNeverUpdatesThem() {
        Company company = company("METER-RETRY");
        ElectricMeter meter = meter(company, "Ampak");
        var first = imports.importReadings(company.getId(), request("a.xlsx", List.of(
                row("Ampak", "2026-11-14T00:03:33.177898", 131526794.9731654))));
        assertEquals(1, first.importedCount());
        var renamed = imports.importReadings(company.getId(), request("renamed.xlsx", List.of(
                row("Ampak", "2026-11-14T00:03:33.177898", 131526794.9731654))));
        assertEquals(0, renamed.importedCount());
        assertEquals(1, renamed.skippedCount());
        assertEquals(1, readings.findByMeter_IdOrderByCreatedOnAsc(meter.getId()).size());
        assertEquals(Instant.parse("2026-11-13T22:03:33.177898Z"), readings.findByMeter_IdOrderByCreatedOnAsc(meter.getId()).get(0).getCreatedOn());
    }

    @Test void aChangedValueAtAnExistingTimestampRejectsTheWholeFileWithoutOverwriting() {
        Company company = company("METER-CONFLICT");
        ElectricMeter a = meter(company, "A");
        ElectricMeter b = meter(company, "B");
        imports.importReadings(company.getId(), request("a.xlsx", List.of(row("A", "2026-11-14T00:03:33.177898", 100))));
        var conflict = request("changed.xlsx", List.of(
                row("B", "2026-11-14T00:03:33.177898", 200),
                row("A", "2026-11-14T00:03:33.177898", 999)));
        assertThrows(ResponseStatusException.class, () -> imports.importReadings(company.getId(), conflict));
        assertEquals(100, readings.findByMeter_IdOrderByCreatedOnAsc(a.getId()).get(0).getTotalActiveEnergyImportTariff1());
        assertTrue(readings.findByMeter_IdOrderByCreatedOnAsc(b.getId()).isEmpty());
    }

    @Test void unknownAmbiguousArchivedAndOtherCompanyMetersAreNeverUsedOrCreated() {
        Company own = company("METER-OWN");
        Company other = company("METER-OTHER");
        ElectricMeter ownMeter = meter(own, "Tarfo#1-7");
        meter(own, " duplicate ");
        meter(own, " duplicate ");
        ElectricMeter archived = meter(own, "archived");
        archived.setArchived(true); meters.saveAndFlush(archived);
        meter(other, "Foreign");

        var result = imports.importReadings(own.getId(), request("mix.xlsx", List.of(
                row("Tarfo#1-7", "2026-09-14T11:35:55.213032", 10),
                row("Unknown", "2026-09-14T11:35:55.213032", 20),
                row("DUPLICATE", "2026-09-14T11:35:55.213032", 30),
                row("archived", "2026-09-14T11:35:55.213032", 40),
                row("Foreign", "2026-09-14T11:35:55.213032", 50))));
        assertEquals(1, result.importedCount());
        assertEquals(4, result.unmatchedMeters().values().stream().mapToInt(Integer::intValue).sum());
        assertEquals(1, readings.findByMeter_IdOrderByCreatedOnAsc(ownMeter.getId()).size());
        assertEquals(4, meters.findAllByCompany_IdOrderByIdAsc(own.getId()).size(), "no meter was created");
        assertTrue(readings.findByMeter_IdOrderByCreatedOnAsc(meters.findAllByCompany_IdOrderByIdAsc(other.getId()).get(0).getId()).isEmpty());
    }

    @Test void aHiddenManualTariffTwoDifferenceAlsoBlocksTheImport() {
        Company company = company("METER-T2");
        ElectricMeter meter = meter(company, "Tariff two");
        var first = row("Tariff two", "2026-09-14T11:35:55.213032", 100);
        readings.saveAndFlush(ElectricMeterEnergyReading.builder()
                .meter(meter).totalActiveEnergyImportTariff1(100).totalActiveEnergyImportTariff2(5)
                .totalActiveEnergyExportTariff1(1).totalActiveEnergyExportTariff2(0)
                .totalReactiveEnergyImportTariff1(2).totalReactiveEnergyImportTariff2(0)
                .totalReactiveEnergyExportTariff1(3).totalReactiveEnergyExportTariff2(0)
                .totalApparentEnergyTariff1(4).totalApparentEnergyTariff2(0)
                .createdOn(Instant.parse("2026-09-14T08:35:55.213032Z")).build());
        assertThrows(ResponseStatusException.class, () -> imports.importReadings(company.getId(), request("t2.xlsx", List.of(first))));
        assertEquals(5, readings.findByMeter_IdOrderByCreatedOnAsc(meter.getId()).get(0).getTotalActiveEnergyImportTariff2());
    }

    @Test void duplicateMeterAndTimeInOneRequestIsRejectedBeforeWriting() {
        Company company = company("METER-ROWDUP");
        ElectricMeter meter = meter(company, "Priemno");
        var duplicate = request("dup.xlsx", List.of(
                row("Priemno", "2026-09-14T11:35:55.213032", 1),
                row(" priemno ", "2026-09-14T11:35:55.213032", 2)));
        assertThrows(ResponseStatusException.class, () -> imports.importReadings(company.getId(), duplicate));
        assertTrue(readings.findByMeter_IdOrderByCreatedOnAsc(meter.getId()).isEmpty());
    }

    @Test void coefficientIsAppliedWhenUsageIsReadButCountersAreStoredAsReported() {
        Company company = company("METER-COEF");
        ElectricMeter meter = meter(company, "Ledena Voda");
        meter.setCoefficient(2.0); meters.saveAndFlush(meter);
        imports.importReadings(company.getId(), request("coef.xlsx", List.of(
                row("Ledena Voda", "2026-09-14T11:35:55.213032", 1000),
                row("Ledena Voda", "2026-09-14T12:35:55.213032", 1100))));
        var stored = readings.findByMeter_IdOrderByCreatedOnAsc(meter.getId());
        assertEquals(1100, stored.get(1).getTotalActiveEnergyImportTariff1());
        assertEquals(100, usage.getOrCompute(stored.get(1)).getTotalActiveEnergyImportTariff1(), 0.000001);
        assertEquals(200, usage.toResponse(usage.getOrCompute(stored.get(1))).getTotalActiveEnergyImportTariff1(), 0.000001);
    }

    @Test void rejectsBadFileRowsAndLimitsWithoutWriting() {
        Company company = company("METER-BAD");
        ElectricMeter meter = meter(company, "Homo OHT");
        assertThrows(ResponseStatusException.class, () -> imports.importReadings(company.getId(),
                request("bad.csv", List.of(row("Homo OHT", "2026-09-14T11:35:55.213032", 1)))));
        assertThrows(ResponseStatusException.class, () -> imports.importReadings(company.getId(),
                request("bad.xlsx", List.of(row("Homo OHT", "not-a-date", 1)))));
        var negative = row("Homo OHT", "2026-09-14T11:35:55.213032", 1); negative.setActiveImport(-1.0);
        assertThrows(ResponseStatusException.class, () -> imports.importReadings(company.getId(), request("bad.xlsx", List.of(negative))));
        assertTrue(readings.findByMeter_IdOrderByCreatedOnAsc(meter.getId()).isEmpty());
    }
}
