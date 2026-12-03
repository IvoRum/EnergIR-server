package com.example.energier.server.service;

import com.example.energier.server.jwt.JwtUtil;
import com.example.energier.server.model.request.AuthenticationRequest;
import com.example.energier.server.model.responce.AuthenticationResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.UserCompany;
import com.example.energier.server.repository.UserCompanyRepository;
import com.example.energier.server.repository.UserRepository;
import com.example.energier.server.type.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class AuthenticationService {
    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;
    private final UserCompanyRepository userCompanyRepository;
    private final AuthenticationManager authenticationManager;

    public AuthenticationResponse authenticate(AuthenticationRequest request) {

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getEmail(),
                        request.getPassword()
                )
        );

        var user = userRepository.findByEmail(request.getEmail()).orElseThrow(
                () -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "user not found"
                )
        );

        // Never preselect the first of multiple memberships. The authenticated
        // client lists /companies and asks the user which company to view.
        List<UserCompany> memberships = userCompanyRepository.findByUser_IdOrderByIdAsc(user.getId());
        Company company = memberships.size() == 1 ? memberships.get(0).getCompany() : null;

        if (user.getAuthorities().contains(new SimpleGrantedAuthority(Role.BANNED.name()))) {
            return AuthenticationResponse.builder()
                    .accessToken(null)
                    .role(user.getRole().toString())
                    .companyId(company != null ? company.getId() : null)
                    .companyCode(company != null ? company.getCode() : null)
                    .companyName(company != null ? company.getName() : null)
                    .build();
        }

        var jwtToken = jwtUtil.generateToken(user);
        //TODO remove when created logger server
        // new LoginActivityLogger(jwtToken,request.getEmail(),request.getIpAddress(),request.getMacAddress()).start();
        return AuthenticationResponse.builder()
                .accessToken(jwtToken)
                .role(user.getRole().toString())
                .companyId(company != null ? company.getId() : null)
                .companyCode(company != null ? company.getCode() : null)
                .companyName(company != null ? company.getName() : null)
                .build();
    }
}
