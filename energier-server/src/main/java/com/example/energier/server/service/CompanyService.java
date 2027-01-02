package com.example.energier.server.service;

import com.example.energier.server.model.responce.CompanyResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.User;
import com.example.energier.server.persistence.UserCompany;
import com.example.energier.server.repository.BannerRef;
import com.example.energier.server.repository.BannerRepository;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.UserCompanyRepository;
import com.example.energier.server.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.List;

/**
 * Company membership.
 *
 * A user may belong to multiple companies. A request selects one membership
 * using X-Company-Code; the header is never trusted without checking access.
 */
@Service
@Transactional
@RequiredArgsConstructor
public class CompanyService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;

    private final CompanyRepository companyRepository;
    private final UserCompanyRepository userCompanyRepository;
    private final UserRepository userRepository;
    private final BannerRepository bannerRepository;
    private final SecureRandom random = new SecureRandom();

    /** Companies the authenticated user is a member of (0, 1 or many). */
    public List<CompanyResponse> getCompaniesForUser(String email) {
        User user = findUser(email);
        return userCompanyRepository.findByUser_IdOrderByIdAsc(user.getId()).stream()
                .map(UserCompany::getCompany)
                .map(this::toResponse)
                .toList();
    }

    /**
     * Resolve the company for every data request. Legacy/edge clients without a
     * header may use their only membership, but never silently the first of many.
     */
    public Integer requireCompanyId(String email) {
        String companyCode = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            companyCode = attributes.getRequest().getHeader("X-Company-Code");
        }
        return requireCompanyId(email, companyCode);
    }

    public Integer requireCompanyId(String email, String companyCode) {
        User user = findUser(email);
        List<Company> memberships = userCompanyRepository.findByUser_IdOrderByIdAsc(user.getId()).stream()
                .map(UserCompany::getCompany).toList();
        if (memberships.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "This user is not attached to a company yet");
        }
        if (companyCode == null || companyCode.isBlank()) {
            if (memberships.size() == 1) return memberships.get(0).getId();
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Select a company using X-Company-Code");
        }
        String selectedCode = companyCode.trim();
        return memberships.stream()
                .filter(company -> company.getCode().equals(selectedCode))
                .map(Company::getId)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "You do not have access to the selected company"
                ));
    }

    /** Creates the user's company. Rejected if they already belong to one. */
    public CompanyResponse createCompanyForUser(String email, String rawName) {
        User user = findUser(email);

        if (userCompanyRepository.existsByUser_Id(user.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "This user already belongs to a company"
            );
        }

        String name = rawName == null ? "" : rawName.trim();
        if (name.length() > 200) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Company name is too long");
        if (name.isEmpty() || name.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Company name must contain 1 to 200 characters");
        }

        Company company = Company.builder()
                .name(name)
                .code(generateCode())
                .createdOn(Instant.now())
                .build();
        company = companyRepository.save(company);

        userCompanyRepository.save(UserCompany.builder()
                .user(user)
                .company(company)
                .createdOn(Instant.now())
                .build());

        return toResponse(company);
    }

    private User findUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private String generateCode() {
        for (int attempt = 0; attempt < 25; attempt++) {
            StringBuilder code = new StringBuilder("PE-");
            for (int i = 0; i < CODE_LENGTH; i++) {
                code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            }
            if (!companyRepository.existsByCode(code.toString())) {
                return code.toString();
            }
        }
        throw new IllegalStateException("Could not generate a unique company code");
    }

    private CompanyResponse toResponse(Company company) {
        BannerRef banner = bannerRepository.findHomeRef(company.getId()).orElse(null);
        return CompanyResponse.builder()
                .id(company.getId())
                .name(company.getName())
                .code(company.getCode())
                .bannerUrl(banner == null ? null : BannerService.imageUrl(banner.getId()))
                .bannerPositionX(banner == null ? null : BannerService.positionOrDefault(banner.getPositionX()))
                .bannerPositionY(banner == null ? null : BannerService.positionOrDefault(banner.getPositionY()))
                .createdOn(company.getCreatedOn())
                .build();
    }
}
