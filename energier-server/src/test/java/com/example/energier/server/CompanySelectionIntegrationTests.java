package com.example.energier.server;

import com.example.energier.server.jwt.JwtUtil;
import com.example.energier.server.persistence.*;
import com.example.energier.server.repository.*;
import com.example.energier.server.type.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real JWT/login/controllers and tenant queries, isolated from all external databases. */
@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=jdbc:h2:mem:company-selection;MODE=PostgreSQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.database=H2",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.default_schema=company_selection",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
@AutoConfigureMockMvc
@Transactional
class CompanySelectionIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired CompanyRepository companies;
    @Autowired UserCompanyRepository memberships;
    @Autowired UserRepository users;
    @Autowired ElectricMeterRepository meters;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtUtil jwt;

    private User user;
    private Company first;
    private Company second;
    private ElectricMeter firstMeter;
    private ElectricMeter secondMeter;
    private String bearer;

    private Company company(String name, String code) {
        return companies.save(Company.builder().name(name).code(code).createdOn(Instant.now()).build());
    }

    private ElectricMeter meter(Company company, String name) {
        return meters.save(ElectricMeter.builder().company(company).edgeId("selection-edge")
                .edgeMeterId(1).address(1).name(name).manufacturer("Siemens").model("PAC3120")
                .active(true).main(false).archived(false).createdOn(Instant.now()).build());
    }

    @BeforeEach
    void fixtures() {
        user = users.save(User.builder().email("multi@example.test").password(encoder.encode("Test-only-password"))
                .role(Role.USER).build());
        first = company("First company", "PE-FIRST");
        second = company("Second company", "PE-SECOND");
        company("Not a membership", "PE-FOREIGN");
        memberships.save(UserCompany.builder().user(user).company(first).createdOn(Instant.now()).build());
        memberships.save(UserCompany.builder().user(user).company(second).createdOn(Instant.now()).build());
        firstMeter = meter(first, "First meter");
        secondMeter = meter(second, "Second meter");
        bearer = "Bearer " + jwt.generateToken(user);
    }

    @Test
    void loginDoesNotSelectTheFirstMembershipAndCompanyListNeedsNoSelection() throws Exception {
        mvc.perform(post("/api/vi/auth/authenticate").header("Host", "localhost")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"multi@example.test\",\"password\":\"Test-only-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.access_token", not(emptyOrNullString())))
                .andExpect(jsonPath("$.companyId").value(nullValue()));
        mvc.perform(get("/api/v1/companies").header("Authorization", bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].code", containsInAnyOrder("PE-FIRST", "PE-SECOND")));
    }

    @Test
    void selectedCompanyScopesBothReadsAndUpdates() throws Exception {
        mvc.perform(get("/api/v1/meters").header("Authorization", bearer).header("X-Company-Code", "PE-SECOND"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Second meter"));
        mvc.perform(get("/api/v1/meters").header("Authorization", bearer).header("X-Company-Code", "PE-FIRST"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("First meter"));
        mvc.perform(put("/api/v1/meters/" + secondMeter.getId()).header("Authorization", bearer)
                        .header("X-Company-Code", "PE-FIRST").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Must not change\"}"))
                .andExpect(status().isNotFound());
        assertEquals("Second meter", meters.findById(secondMeter.getId()).orElseThrow().getName());
        mvc.perform(put("/api/v1/meters/" + secondMeter.getId()).header("Authorization", bearer)
                        .header("X-Company-Code", "PE-SECOND").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Updated in second\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated in second"));
        assertEquals("First meter", meters.findById(firstMeter.getId()).orElseThrow().getName());
    }

    @Test
    void missingOrUnauthorizedSelectionsAreRejectedForReadsAndWrites() throws Exception {
        mvc.perform(get("/api/v1/meters").header("Authorization", bearer))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("X-Company-Code")));
        mvc.perform(get("/api/v1/meters").header("Authorization", bearer).header("X-Company-Code", "PE-FOREIGN"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.message", containsString("access")));
        mvc.perform(put("/api/v1/meters/" + firstMeter.getId()).header("Authorization", bearer)
                        .header("X-Company-Code", "PE-FOREIGN").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Must not change\"}"))
                .andExpect(status().isForbidden());
        assertEquals("First meter", meters.findById(firstMeter.getId()).orElseThrow().getName());
        mvc.perform(get("/api/v1/companies").header("Authorization", bearer).header("X-Company-Code", "PE-FOREIGN"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void edgeIngestionRequiresCompanySelectionAndScopesDuplicateLookup() throws Exception {
        String payload = "{\"edgeId\":\"selection-edge\",\"edgeMeterId\":1,\"voltageL1\":230,\"voltageL2\":231,\"voltageL3\":232,\"amperageL1\":1,\"amperageL2\":2,\"amperageL3\":3}";
        for (String endpoint : new String[]{"/api/v1/readings", "/api/v1/readings/voltage", "/api/v1/readings/amperage"}) {
            mvc.perform(post(endpoint).contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isUnauthorized());
            mvc.perform(post(endpoint).header("Authorization", bearer)
                            .contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isBadRequest());
            mvc.perform(post(endpoint).header("Authorization", bearer).header("X-Company-Code", "PE-FOREIGN")
                            .contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isForbidden());
            mvc.perform(post(endpoint).header("Authorization", bearer).header("X-Company-Code", "PE-FIRST")
                            .contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isCreated());
        }
    }

    @Test
    void invalidLoginAndRegistrationAreRejectedBeforeDatabaseWork() throws Exception {
        mvc.perform(post("/api/vi/auth/authenticate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/vi/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"valid@example.test\",\"password\":\"short\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void singleCompanyEdgeAccountStillWorksWithoutSelectionHeader() throws Exception {
        User edgeUser = users.save(User.builder().email("edge@example.test").password(encoder.encode("test"))
                .role(Role.USER).build());
        memberships.save(UserCompany.builder().user(edgeUser).company(second).createdOn(Instant.now()).build());
        mvc.perform(get("/api/v1/meters").header("Authorization", "Bearer " + jwt.generateToken(edgeUser)))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Second meter"));
    }
}
