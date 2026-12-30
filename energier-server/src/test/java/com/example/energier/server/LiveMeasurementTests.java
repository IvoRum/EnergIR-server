package com.example.energier.server;

import com.example.energier.server.model.request.CompleteLiveMeasurementRequest;
import com.example.energier.server.model.responce.LiveMeasurement;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.repository.*;
import com.example.energier.server.service.CompanyService;
import com.example.energier.server.service.LiveMeasurementService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.config.import=optional:file:./no-live-qa-secrets.yml",
        "spring.datasource.url=jdbc:h2:mem:live-tests;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;NON_KEYWORDS=VALUE",
        "spring.datasource.driver-class-name=org.h2.Driver", "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect", "spring.jpa.database=H2",
        "spring.jpa.properties.hibernate.default_schema=public", "spring.jpa.properties.hibernate.hbm2ddl.create_namespaces=false",
        "spring.jpa.hibernate.ddl-auto=create-drop", "spring.jpa.show-sql=false"
})
@Transactional
@AutoConfigureMockMvc
class LiveMeasurementTests {
    @Autowired LiveMeasurementService live;
    @Autowired CompanyRepository companies;
    @Autowired ElectricMeterRepository meters;
    @Autowired LiveMeasurementRequestRepository commands;
    @Autowired ObjectMapper json;
    @Autowired MockMvc mvc;
    @MockBean CompanyService companyService;
    Company company;
    ElectricMeter meter;

    @BeforeEach void setup() {
        company = companies.save(Company.builder().name("Live QA").code(UUID.randomUUID().toString()).createdOn(Instant.now()).build());
        meter = meters.save(ElectricMeter.builder().company(company).edgeId("qa-edge").edgeMeterId(42)
                .address(17).name("QA meter").manufacturer("QA").model("PAC").active(true)
                .archived(false).coefficient(100.0).createdOn(Instant.now()).build());
    }

    private LiveMeasurement snapshot(Instant time, Double power, Double factor) {
        return new LiveMeasurement(time, time.plusMillis(1), 400.25, 399.5, 401.75,
                10.5, 20.25, 30.75, 1.25, power, 2.5, -0.5, 3.5, factor, 12.5);
    }

    @Test void freshRequestClaimCompletionAndNoCoefficientOrSecondKwConversion() {
        var request = live.request(company.getId(), meter.getId());
        assertEquals("PENDING", request.status());
        assertNull(request.measurement());
        assertEquals(request.id(), live.request(company.getId(), meter.getId()).id(), "coalesce double clicks");
        var claimed = live.claim(company.getId(), "qa-edge");
        assertEquals("READING", claimed.status());
        assertEquals(42, claimed.edgeMeterId());
        assertEquals(17, claimed.address());
        assertNull(live.claim(company.getId(), "qa-edge"), "claimed request is not read twice");
        var data = snapshot(Instant.now(), 1.5, 0.95);
        live.complete(company.getId(), "qa-edge", request.id(), new CompleteLiveMeasurementRequest(42, data, null));
        var finished = live.get(company.getId(), meter.getId(), request.id());
        assertEquals("COMPLETED", finished.status());
        assertEquals(data, finished.measurement());
        assertEquals(1.5, finished.measurement().activePowerL1Kw());
        assertEquals(-0.5, finished.measurement().activePowerL3Kw());
        assertNotEquals(request.id(), live.request(company.getId(), meter.getId()).id(), "refresh must read again");
    }

    @Test void tenantAndMeterAndEdgeBoundariesAreEnforced() {
        var request = live.request(company.getId(), meter.getId());
        assertThrows(ResponseStatusException.class, () -> live.request(-1, meter.getId()));
        assertThrows(ResponseStatusException.class, () -> live.get(-1, meter.getId(), request.id()));
        assertThrows(ResponseStatusException.class, () -> live.get(company.getId(), -1, request.id()));
        assertNull(live.claim(-1, "qa-edge"));
        assertNull(live.claim(company.getId(), "other-edge"));
        live.claim(company.getId(), "qa-edge");
        assertThrows(ResponseStatusException.class, () -> live.complete(company.getId(), "other-edge", request.id(), new CompleteLiveMeasurementRequest(42, snapshot(Instant.now(), 1.0, 1.0), null)));
        assertThrows(ResponseStatusException.class, () -> live.complete(company.getId(), "qa-edge", request.id(), new CompleteLiveMeasurementRequest(17, snapshot(Instant.now(), 1.0, 1.0), null)));
    }

    @Test void offlineRequestExpiresAndLateResultCannotBecomeCurrent() {
        var request = live.request(company.getId(), meter.getId());
        commands.findById(request.id()).orElseThrow().setExpiresOn(Instant.now().minusSeconds(1));
        assertEquals("TIMEOUT", live.get(company.getId(), meter.getId(), request.id()).status());
        assertNull(live.claim(company.getId(), "qa-edge"));
        assertThrows(ResponseStatusException.class, () -> live.complete(company.getId(), "qa-edge", request.id(), new CompleteLiveMeasurementRequest(42, snapshot(Instant.now(), 1.0, 1.0), null)));
        assertNotEquals(request.id(), live.request(company.getId(), meter.getId()).id());
    }

    @Test void meterFailureReturnsNoMeasurementAndSanitisesError() {
        var request = live.request(company.getId(), meter.getId());
        live.claim(company.getId(), "qa-edge");
        var failed = live.complete(company.getId(), "qa-edge", request.id(), new CompleteLiveMeasurementRequest(42, null, "private serial path"));
        assertEquals("FAILED", failed.status());
        assertEquals("METER_READ_FAILED", failed.error());
        assertNull(failed.measurement());
    }

    @Test void missingNonFiniteStaleFutureAndOutOfRangeValuesCannotBeDisplayed() {
        var request = live.request(company.getId(), meter.getId());
        live.claim(company.getId(), "qa-edge");
        for (LiveMeasurement invalid : new LiveMeasurement[]{null, snapshot(Instant.now(), null, 1.0),
                snapshot(Instant.now(), Double.NaN, 1.0), snapshot(Instant.now(), Double.POSITIVE_INFINITY, 1.0),
                snapshot(Instant.now(), 1.0, 1.2), snapshot(Instant.now().minusSeconds(100), 1.0, 1.0),
                snapshot(Instant.now().plusSeconds(100), 1.0, 1.0)}) {
            assertThrows(ResponseStatusException.class, () -> live.complete(company.getId(), "qa-edge", request.id(), new CompleteLiveMeasurementRequest(42, invalid, null)));
        }
        assertNull(live.get(company.getId(), meter.getId(), request.id()).measurement());
    }

    @Test void inactiveArchivedAndInvalidAddressMetersAreRejected() {
        meter.setActive(false);
        assertThrows(ResponseStatusException.class, () -> live.request(company.getId(), meter.getId()));
        meter.setActive(true); meter.setArchived(true);
        assertThrows(ResponseStatusException.class, () -> live.request(company.getId(), meter.getId()));
        meter.setArchived(false); meter.setAddress(0);
        assertThrows(ResponseStatusException.class, () -> live.request(company.getId(), meter.getId()));
    }

    @Test void completedRequestCannotBeOverwritten() {
        var request = live.request(company.getId(), meter.getId());
        live.claim(company.getId(), "qa-edge");
        var body = new CompleteLiveMeasurementRequest(42, snapshot(Instant.now(), 1.5, 0.95), null);
        live.complete(company.getId(), "qa-edge", request.id(), body);
        assertThrows(ResponseStatusException.class, () -> live.complete(company.getId(), "qa-edge", request.id(), new CompleteLiveMeasurementRequest(42, null, "error")));
        assertEquals("COMPLETED", live.get(company.getId(), meter.getId(), request.id()).status());
    }

    @Test void deletingMeterDoesNotLeaveARequestForeignKeyBlocker() {
        live.request(company.getId(), meter.getId());
        meters.delete(meter);
        meters.flush();
        assertEquals(0, commands.count());
    }

    @Test void httpRequiresAuthentication() throws Exception {
        mvc.perform(post("/api/v1/meters/" + meter.getId() + "/live-measurements")).andExpect(status().isUnauthorized());
    }

    @Test @WithMockUser(username = "live-qa")
    void httpContractFromButtonThroughEdgeAndBack() throws Exception {
        when(companyService.requireCompanyId("live-qa")).thenReturn(company.getId());
        String base = "/api/v1/meters/" + meter.getId() + "/live-measurements";
        var body = mvc.perform(post(base)).andExpect(status().isAccepted())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.status").value("PENDING")).andReturn().getResponse().getContentAsString();
        String id = json.readTree(body).get("id").asText();
        mvc.perform(post("/api/v1/live-measurements/edge/qa-edge/claim"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.edgeMeterId").value(42)).andExpect(jsonPath("$.address").value(17));
        mvc.perform(put("/api/v1/live-measurements/edge/qa-edge/" + id).contentType("application/json")
                .content(json.writeValueAsString(new CompleteLiveMeasurementRequest(42, snapshot(Instant.now(), 1.5, 0.95), null))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(get(base + "/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.measurement.activePowerL1Kw").value(1.5))
                .andExpect(jsonPath("$.measurement.voltageL1L2").value(400.25));
        mvc.perform(post("/api/v1/live-measurements/edge/qa-edge/claim")).andExpect(status().isNoContent());
    }
}
