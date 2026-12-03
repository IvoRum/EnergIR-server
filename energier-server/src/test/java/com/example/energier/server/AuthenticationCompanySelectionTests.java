package com.example.energier.server;

import com.example.energier.server.jwt.JwtUtil;
import com.example.energier.server.model.request.AuthenticationRequest;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.User;
import com.example.energier.server.persistence.UserCompany;
import com.example.energier.server.repository.UserCompanyRepository;
import com.example.energier.server.repository.UserRepository;
import com.example.energier.server.service.AuthenticationService;
import com.example.energier.server.type.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthenticationCompanySelectionTests {
    @Mock JwtUtil jwt;
    @Mock UserRepository users;
    @Mock UserCompanyRepository memberships;
    @Mock AuthenticationManager authentication;
    @InjectMocks AuthenticationService service;

    private User user;
    private Company first;

    @BeforeEach
    void fixtures() {
        user = User.builder().id(1).email("member@example.test").role(Role.USER).build();
        first = Company.builder().id(11).name("First company").code("PE-FIRST").build();
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(jwt.generateToken(user)).thenReturn("test-jwt");
    }

    @Test
    void multipleCompaniesDoNotPreselectOneDuringLogin() {
        Company second = Company.builder().id(12).name("Second").code("PE-SECOND").build();
        when(memberships.findByUser_IdOrderByIdAsc(1)).thenReturn(List.of(
                UserCompany.builder().user(user).company(first).build(),
                UserCompany.builder().user(user).company(second).build()));
        var response = service.authenticate(AuthenticationRequest.builder().email(user.getEmail()).password("test").build());
        assertEquals("test-jwt", response.getAccessToken());
        assertNull(response.getCompanyId());
        assertNull(response.getCompanyCode());
        assertNull(response.getCompanyName());
    }

    @Test
    void singleCompanyKeepsTheLegacyLoginHintForOtherClients() {
        when(memberships.findByUser_IdOrderByIdAsc(1)).thenReturn(List.of(
                UserCompany.builder().user(user).company(first).build()));
        var response = service.authenticate(AuthenticationRequest.builder().email(user.getEmail()).password("test").build());
        assertEquals(11, response.getCompanyId());
        assertEquals("PE-FIRST", response.getCompanyCode());
    }

    @Test
    void noCompanyCanStillAuthenticateToReachOnboarding() {
        when(memberships.findByUser_IdOrderByIdAsc(1)).thenReturn(List.of());
        var response = service.authenticate(AuthenticationRequest.builder().email(user.getEmail()).password("test").build());
        assertEquals("test-jwt", response.getAccessToken());
        assertNull(response.getCompanyId());
    }
}
