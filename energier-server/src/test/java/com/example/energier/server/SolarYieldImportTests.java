package com.example.energier.server;

import com.example.energier.server.model.request.SolarYieldImportRequest;
import com.example.energier.server.model.request.UpdateSolarReadingRequest;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.SolarPanel;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.SolarPanelRepository;
import com.example.energier.server.repository.SolarReadingRepository;
import com.example.energier.server.service.SolarService;
import com.example.energier.server.service.SolarYieldImportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = {
        "spring.config.import=optional:file:./no-solar-qa-secrets.yml",
        "spring.datasource.url=jdbc:h2:mem:solar-yield-tests;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect", "spring.jpa.database=H2",
        "spring.jpa.properties.hibernate.default_schema=public", "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces=false",
        "spring.jpa.show-sql=false"
})
@Transactional
class SolarYieldImportTests {
    @Autowired SolarYieldImportService imports;
    @Autowired SolarService solar;
    @Autowired CompanyRepository companies;
    @Autowired SolarPanelRepository panels;
    @Autowired SolarReadingRepository readings;

    private Company company(String code) {
        return companies.save(Company.builder().name("Solar import QA").code(code).createdOn(Instant.now()).build());
    }
    private SolarPanel panel(Company company, String name) {
        return panels.save(SolarPanel.builder().company(company).name(name).unit("kW").capacity(60)
                .currentOutput(5).status("low_output").efficiency(8).createdOn(Instant.now()).build());
    }
    private SolarYieldImportRequest request(String... names) {
        SolarYieldImportRequest request = new SolarYieldImportRequest();
        request.setDate("2026-01-08"); request.setFileName("Доклад за инвертора_08-01-2026.xlsx");
        request.setRows(java.util.Arrays.stream(names).map(name -> {
            SolarYieldImportRequest.Row row = new SolarYieldImportRequest.Row();
            row.setDeviceName(name); row.setYieldKwh(59.31); row.setSourceRow(3); return row;
        }).toList());
        return request;
    }

    @Test void savesKwhToCorrectCompanyAndPreservesPowerThenSkipsReimport() {
        Company own = company("SOLAR-OWN"); Company other = company("SOLAR-OTHER");
        SolarPanel target = panel(own, "Inverter(COM1-14)");
        SolarPanel foreign = panel(other, "Inverter(COM1-14)");
        var result = imports.importYield(own.getId(), request("  inverter(COM1-14) "));
        assertEquals(1, result.importedCount());
        var response = result.panels().get(0);
        assertEquals(target.getId(), response.getId());
        assertEquals(5, response.getCurrentOutput());
        assertEquals("kW", response.getUnit());
        assertEquals("kWh", response.getReadings().get(0).getUnit());
        assertEquals(59.31, response.getReadings().get(0).getPowerOutput());
        assertEquals("2026-01-08", response.getReadings().get(0).getDate());
        assertNotNull(response.getReadings().get(0).getImportSource());
        assertEquals(0, readings.findByPanel_IdOrderByRecordedOnAsc(foreign.getId()).size());
        var renamed = request("Inverter(COM1-14)"); renamed.setFileName("renamed.xlsx");
        assertEquals(1, imports.importYield(own.getId(), renamed).skippedCount());
        assertEquals(1, readings.findByPanel_IdOrderByRecordedOnAsc(target.getId()).size());
    }

    @Test void validatesWholeReportBeforeWritingAndNeverCreatesUnmatchedPanels() {
        Company company = company("SOLAR-INVALID"); SolarPanel target = panel(company, "known");
        assertThrows(ResponseStatusException.class, () -> imports.importYield(company.getId(), request("known", "unknown")));
        assertTrue(readings.findByPanel_IdOrderByRecordedOnAsc(target.getId()).isEmpty());
        assertEquals(1, panels.findAllByCompany_IdOrderByIdAsc(company.getId()).size());
    }

    @Test void rejectsAmbiguousArchivedDuplicateNegativeAndNonXlsxInputs() {
        Company company = company("SOLAR-MATCH");
        panel(company, "same"); panel(company, " SAME ");
        SolarPanel archived = panel(company, "archived"); archived.setArchived(true); panels.saveAndFlush(archived);
        assertThrows(ResponseStatusException.class, () -> imports.importYield(company.getId(), request("same")));
        assertThrows(ResponseStatusException.class, () -> imports.importYield(company.getId(), request("archived")));
        panel(company, "unique");
        assertThrows(ResponseStatusException.class, () -> imports.importYield(company.getId(), request("unique", " UNIQUE ")));
        var negative = request("unique"); negative.getRows().get(0).setYieldKwh(-1.0);
        assertThrows(ResponseStatusException.class, () -> imports.importYield(company.getId(), negative));
        var csv = request("unique"); csv.setFileName("report.csv");
        assertThrows(ResponseStatusException.class, () -> imports.importYield(company.getId(), csv));
    }

    @Test void conflictingReimportDoesNotOverwriteExistingYieldOrSaveOtherRows() {
        Company company = company("SOLAR-CONFLICT"); SolarPanel a = panel(company, "A"); SolarPanel b = panel(company, "B");
        imports.importYield(company.getId(), request("A"));
        var request = request("B", "A"); request.getRows().get(1).setYieldKwh(99.0);
        assertThrows(ResponseStatusException.class, () -> imports.importYield(company.getId(), request));
        assertTrue(readings.findByPanel_IdOrderByRecordedOnAsc(b.getId()).isEmpty());
        assertEquals(59.31, readings.findByPanel_IdOrderByRecordedOnAsc(a.getId()).get(0).getPowerOutput());
    }

    @Test void zeroYieldRemainsARealRecord() {
        Company company = company("SOLAR-ZERO"); panel(company, "zero");
        var request = request("zero"); request.getRows().get(0).setYieldKwh(0.0);
        assertEquals(1, imports.importYield(company.getId(), request).importedCount());
        assertEquals(0, solar.getAll(company.getId()).get(0).getReadings().get(0).getPowerOutput());
    }

    @Test void importedYieldCanBeCorrectedOrDeletedWithoutChangingInstantaneousPower() {
        Company company = company("SOLAR-EDIT"); SolarPanel target = panel(company, "edit");
        imports.importYield(company.getId(), request("edit"));
        var reading = readings.findByPanel_IdOrderByRecordedOnAsc(target.getId()).get(0);
        var edit = new UpdateSolarReadingRequest(); edit.setPowerOutput(60.0);
        assertEquals(5, solar.updateReading(company.getId(), target.getId(), reading.getId(), edit).getCurrentOutput());
        solar.deleteReading(company.getId(), target.getId(), reading.getId());
        assertEquals(5, solar.getById(company.getId(), target.getId()).getCurrentOutput());
        assertEquals(1, imports.importYield(company.getId(), request("edit")).importedCount());
    }
}
