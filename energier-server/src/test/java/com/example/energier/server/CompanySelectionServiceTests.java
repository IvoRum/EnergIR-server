package com.example.energier.server;

import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.User;
import com.example.energier.server.persistence.UserCompany;
import com.example.energier.server.repository.BannerRepository;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.UserCompanyRepository;
import com.example.energier.server.repository.UserRepository;
import com.example.energier.server.service.CompanyService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CompanySelectionServiceTests {
    @Mock CompanyRepository companies;
    @Mock UserCompanyRepository memberships;
    @Mock UserRepository users;
    @Mock BannerRepository banners;
    @InjectMocks CompanyService service;

    private User user;
    private Company first;
    private Company second;

    @BeforeEach
    void fixtures() {
        RequestContextHolder.resetRequestAttributes();
        user = User.builder().id(1).email("member@example.test").build();
        first = Company.builder().id(11).code("PE-FIRST").name("First company").build();
        second = Company.builder().id(12).code("PE-SECOND").name("Second company").build();
        when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    private void belongsTo(Company... values) {
        when(memberships.findByUser_IdOrderByIdAsc(user.getId())).thenReturn(
                List.of(values).stream().map(company -> UserCompany.builder().user(user).company(company).build()).toList());
    }

    @Test
    void listsAllAndOnlyTheUsersMemberships() {
        belongsTo(first, second);
        assertEquals(List.of(11, 12), service.getCompaniesForUser(user.getEmail()).stream().map(c -> c.getId()).toList());
        verifyNoInteractions(companies);
    }

    @Test
    void secondCompanyCanBeSelectedInsteadOfSilentlyUsingTheFirst() {
        belongsTo(first, second);
        assertEquals(12, service.requireCompanyId(user.getEmail(), "PE-SECOND"));
        assertEquals(11, service.requireCompanyId(user.getEmail(), "PE-FIRST"));
    }

    @Test
    void everyControllerUsingTheExistingResolverReadsTheRequestHeader() {
        belongsTo(first, second);
        var request = new MockHttpServletRequest();
        request.addHeader("X-Company-Code", " PE-SECOND ");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        assertEquals(12, service.requireCompanyId(user.getEmail()));
    }

    @Test
    void multipleMembershipsWithoutSelectionAreRejected() {
        belongsTo(first, second);
        var error = assertThrows(ResponseStatusException.class,
                () -> service.requireCompanyId(user.getEmail()));
        assertEquals(400, error.getStatusCode().value());
        assertTrue(error.getReason().contains("X-Company-Code"));
    }

    @Test
    void blankSelectionCannotBypassTheMultiCompanyChoice() {
        belongsTo(first, second);
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.requireCompanyId(user.getEmail(), "   ")).getStatusCode().value());
    }

    @Test
    void selectingANonMemberCompanyIsForbidden() {
        belongsTo(first, second);
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.requireCompanyId(user.getEmail(), "PE-FOREIGN")).getStatusCode().value());
        verifyNoInteractions(companies);
    }

    @Test
    void singleCompanyEdgeClientsStillWorkWithoutAHeader() {
        belongsTo(first);
        assertEquals(11, service.requireCompanyId(user.getEmail()));
        assertEquals(11, service.requireCompanyId(user.getEmail(), "PE-FIRST"));
    }

    @Test
    void wrongHeaderIsNotIgnoredEvenForASingleCompanyUser() {
        belongsTo(first);
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.requireCompanyId(user.getEmail(), "PE-SECOND")).getStatusCode().value());
    }

    @Test
    void noMembershipDoesNotAllowDataAccess() {
        belongsTo();
        assertTrue(service.getCompaniesForUser(user.getEmail()).isEmpty());
        assertEquals(403, assertThrows(ResponseStatusException.class,
                () -> service.requireCompanyId(user.getEmail(), "PE-FIRST")).getStatusCode().value());
    }
}
