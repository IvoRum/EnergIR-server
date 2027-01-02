package com.example.energier.server;

import com.example.energier.server.config.AuthRateLimitFilter;
import com.example.energier.server.jwt.JwtUtil;
import com.example.energier.server.model.request.CreateProductRequest;
import com.example.energier.server.persistence.*;
import com.example.energier.server.repository.*;
import com.example.energier.server.type.Role;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.config.import=",
        "spring.datasource.url=jdbc:h2:mem:public-id-security;MODE=PostgreSQL;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.database=H2",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.default_schema=public_id_security",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
@AutoConfigureMockMvc
@Transactional
class PublicIdSecurityTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CompanyRepository companies;
    @Autowired UserRepository users;
    @Autowired UserCompanyRepository memberships;
    @Autowired ElectricMeterRepository meters;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtUtil jwt;

    private User user;
    private ElectricMeter meter;
    private String bearer;

    @BeforeEach
    void setup() {
        user = users.save(User.builder().email("ids@example.test").password(encoder.encode("Test-only-password"))
                .role(Role.USER).build());
        Company company = companies.save(Company.builder().name("IDs company").code("PE-IDS")
                .createdOn(Instant.now()).build());
        memberships.save(UserCompany.builder().user(user).company(company).createdOn(Instant.now()).build());
        meter = meters.save(ElectricMeter.builder().company(company).edgeId("ids-edge").edgeMeterId(42)
                .address(17).name("IDs meter").manufacturer("QA").model("PAC").active(true).main(false)
                .archived(false).createdOn(Instant.now()).build());
        bearer = "Bearer " + jwt.generateToken(user);
    }

    private JsonNode postJson(String path, String body, int status) throws Exception {
        String response = mvc.perform(post(path).header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(status)).andReturn().getResponse().getContentAsString();
        return json.readTree(response);
    }

    @Test
    void databaseIdsAreNeverEmittedAndOpaqueTokensRoundTrip() throws Exception {
        String list = mvc.perform(get("/api/v1/meters").header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andReturn().getResponse().getContentAsString();
        JsonNode item = json.readTree(list).get(0);
        String token = item.get("id").textValue();
        assertTrue(token.startsWith("p_"));
        assertFalse(token.matches("[0-9]+"));
        assertEquals(42, item.get("edgeMeterId").intValue(), "Modbus address must remain numeric");

        mvc.perform(get("/api/v1/meters/" + token).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("IDs meter"))
                .andExpect(jsonPath("$.id").value(token));
        mvc.perform(get("/api/v1/meters/not-a-valid-token").header("Authorization", bearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));
    }

    @Test
    void opaqueForeignKeysInJsonAreDecodedBeforeTenantValidation() throws Exception {
        JsonNode group = postJson("/api/v1/production/groups", "{\"name\":\"Opaque group\"}", 201);
        String groupToken = group.get("id").textValue();
        assertTrue(groupToken.startsWith("p_"));

        CreateProductRequest request = new CreateProductRequest();
        request.setName("Opaque product");
        request.setGroupId(1);
        String body = json.writeValueAsString(request).replace("\"groupId\":1", "\"groupId\":\"" + groupToken + "\"");
        JsonNode product = postJson("/api/v1/production", body, 201);
        assertTrue(product.get("id").textValue().startsWith("p_"));
        assertEquals(groupToken, product.get("groupId").textValue());
    }

    @Test
    void invalidAndOversizedBodiesFailWithoutLeakingInternals() throws Exception {
        mvc.perform(post("/api/vi/auth/authenticate").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fields.email").exists());
        mvc.perform(post("/api/vi/auth/authenticate").contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"));
        mvc.perform(post("/api/vi/auth/authenticate").contentType(MediaType.APPLICATION_JSON)
                        .content("x".repeat(1_048_577)))
                .andExpect(status().isPayloadTooLarge());
        mvc.perform(get("/health")).andExpect(status().isOk())
                .andExpect(header().string("Content-Security-Policy",
                        "default-src 'none'; frame-ancestors 'none'"));
    }

    @Test
    void authRateLimitIsBoundedAndReturns429() throws Exception {
        AuthRateLimitFilter filter = new AuthRateLimitFilter(2, 60);
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/vi/auth/authenticate");
            request.setRemoteAddr("192.0.2.5");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request, response, (req, res) -> {});
            assertEquals(200, response.getStatus());
        }
        MockHttpServletRequest blocked = new MockHttpServletRequest("POST", "/api/vi/auth/authenticate");
        blocked.setRemoteAddr("192.0.2.5");
        MockHttpServletResponse blockedResponse = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedResponse, (req, res) -> fail("blocked request reached the chain"));
        assertEquals(429, blockedResponse.getStatus());
        assertEquals("60", blockedResponse.getHeader("Retry-After"));
    }
}
