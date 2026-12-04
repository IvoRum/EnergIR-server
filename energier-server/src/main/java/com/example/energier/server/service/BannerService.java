package com.example.energier.server.service;

import com.example.energier.server.model.responce.BannerResponse;
import com.example.energier.server.persistence.Banner;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.Product;
import com.example.energier.server.repository.BannerRepository;
import com.example.energier.server.repository.BannerSummary;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URLConnection;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Banner images, stored as bytes in the database and scoped to a company.
 *
 * <p>Uploading a banner for a product (or for the home page, when
 * {@code productId} is omitted) replaces the previous one, so each product and
 * each company has at most one banner.</p>
 */
@Service
@Transactional
@RequiredArgsConstructor
public class BannerService {

    private static final String IMAGE_URL_PREFIX = "/api/v1/banners/";
    private static final String IMAGE_URL_SUFFIX = "/image";
    private static final long DEFAULT_MAX_SIZE_BYTES = 5L * 1024 * 1024;

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/jpg",
            "image/webp",
            "image/gif"
    );

    private final BannerRepository bannerRepository;
    private final ProductRepository productRepository;
    private final CompanyRepository companyRepository;

    @Value("${spring.app.banner.max-size-bytes:" + DEFAULT_MAX_SIZE_BYTES + "}")
    private long maxSizeBytes = DEFAULT_MAX_SIZE_BYTES;

    /** Relative URL of a banner's raw image, or null when there is no banner. */
    public static String imageUrl(Integer bannerId) {
        return bannerId == null ? null : IMAGE_URL_PREFIX + bannerId + IMAGE_URL_SUFFIX;
    }

    /** Focal point percentage, defaulting to center (50) when not set. */
    public static double positionOrDefault(Double value) {
        return value == null ? 50.0 : value;
    }

    /** Banner metadata for the whole company (product banners and the home banner). */
    @Transactional(readOnly = true)
    public List<BannerResponse> getAll(Integer companyId) {
        return bannerRepository.findAllSummaries(companyId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public BannerResponse getById(Integer companyId, Integer id) {
        return toResponse(findBanner(companyId, id));
    }

    /** The banner with its bytes, for the image endpoint. */
    @Transactional(readOnly = true)
    public Banner getImage(Integer companyId, Integer id) {
        return findBanner(companyId, id);
    }

    /**
     * Creates or replaces a banner.
     *
     * @param productId the product the banner belongs to, or null for the
     *                  company home-page banner
     * @param positionX focal point X percentage (0–100), or null to keep it
     * @param positionY focal point Y percentage (0–100), or null to keep it
     */
    public BannerResponse upload(
            Integer companyId,
            Integer productId,
            Double positionX,
            Double positionY,
            String orientation,
            MultipartFile file
    ) {
        validateFile(file);
        validatePosition("positionX", positionX);
        validatePosition("positionY", positionY);
        String requestedOrientation = normalizeOrientation(orientation);

        Product product = productId == null ? null : findProduct(companyId, productId);
        String contentType = resolveContentType(file);
        Instant now = Instant.now();

        Banner banner = (product == null
                ? bannerRepository.findByCompany_IdAndProductIsNull(companyId)
                : bannerRepository.findByCompany_IdAndProduct_Id(companyId, product.getId()))
                .orElseGet(() -> Banner.builder()
                        .company(findCompany(companyId))
                        .product(product)
                        .createdOn(now)
                        .build());

        try {
            banner.setData(file.getBytes());
        } catch (IOException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Could not read the uploaded image", exception);
        }
        banner.setContentType(contentType);
        banner.setFileName(cleanFileName(file.getOriginalFilename()));
        banner.setSize(file.getSize());
        if (positionX != null) banner.setPositionX(positionX);
        if (positionY != null) banner.setPositionY(positionY);
        if (requestedOrientation != null) {
            banner.setOrientation(requestedOrientation);
        } else if (banner.getOrientation() == null) {
            banner.setOrientation("HORIZONTAL");
        }
        banner.setUpdatedOn(now);

        return toResponse(bannerRepository.save(banner));
    }

    /** Moves the visible focal point of a banner without replacing the image. */
    public BannerResponse updatePosition(
            Integer companyId,
            Integer id,
            Double positionX,
            Double positionY
    ) {
        if (positionX == null && positionY == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "At least one position value is required");
        }
        validatePosition("positionX", positionX);
        validatePosition("positionY", positionY);

        Banner banner = findBanner(companyId, id);
        if (positionX != null) banner.setPositionX(positionX);
        if (positionY != null) banner.setPositionY(positionY);
        banner.setUpdatedOn(Instant.now());

        return toResponse(bannerRepository.save(banner));
    }

    public void delete(Integer companyId, Integer id) {
        bannerRepository.delete(findBanner(companyId, id));
    }

    /** Removes a product's banner when the product itself is deleted. */
    public void deleteForProduct(Integer productId) {
        bannerRepository.deleteAllByProduct_Id(productId);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private Banner findBanner(Integer companyId, Integer id) {
        return bannerRepository.findByIdAndCompany_Id(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Banner with id " + id + " not found"));
    }

    private Product findProduct(Integer companyId, Integer productId) {
        return productRepository.findByIdAndCompany_Id(productId, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Product with id " + productId + " not found"));
    }

    private Company findCompany(Integer companyId) {
        return companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Banner image is required");
        }
        if (file.getSize() > maxSizeBytes) {
            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "Banner image must be at most " + (maxSizeBytes / (1024 * 1024)) + " MB");
        }
    }

    private String normalizeOrientation(String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (!normalized.equals("HORIZONTAL") && !normalized.equals("VERTICAL")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "orientation must be HORIZONTAL or VERTICAL");
        }
        return normalized;
    }

    private String orientationOrDefault(String value) {
        return value == null || value.isBlank() ? "HORIZONTAL" : value;
    }

    private void validatePosition(String field, Double value) {
        if (value != null && (!Double.isFinite(value) || value < 0 || value > 100)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, field + " must be a number between 0 and 100");
        }
    }

    private String resolveContentType(MultipartFile file) {
        String contentType = file.getContentType();
        if (contentType == null || contentType.isBlank()) {
            String fileName = file.getOriginalFilename();
            contentType = fileName == null ? null : URLConnection.guessContentTypeFromName(fileName);
        }
        if (contentType == null) {
            contentType = "";
        }

        contentType = contentType.toLowerCase(Locale.ROOT);
        int parameterStart = contentType.indexOf(';');
        if (parameterStart >= 0) {
            contentType = contentType.substring(0, parameterStart).trim();
        }

        if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new ResponseStatusException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "Unsupported image type. Allowed types: PNG, JPEG, WEBP, GIF");
        }
        return contentType;
    }

    /** Keeps only the base name so browsers cannot receive a path in the header. */
    private String cleanFileName(String originalName) {
        if (originalName == null) return null;
        String name = originalName.replace('\\', '/');
        int lastSlash = name.lastIndexOf('/');
        if (lastSlash >= 0) {
            name = name.substring(lastSlash + 1);
        }
        name = name.trim();
        if (name.isEmpty()) return null;
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private BannerResponse toResponse(Banner banner) {
        return BannerResponse.builder()
                .id(banner.getId())
                .productId(banner.getProduct() != null ? banner.getProduct().getId() : null)
                .url(imageUrl(banner.getId()))
                .contentType(banner.getContentType())
                .fileName(banner.getFileName())
                .size(banner.getSize())
                .positionX(positionOrDefault(banner.getPositionX()))
                .positionY(positionOrDefault(banner.getPositionY()))
                .orientation(orientationOrDefault(banner.getOrientation()))
                .createdOn(banner.getCreatedOn())
                .updatedOn(banner.getUpdatedOn())
                .build();
    }

    private BannerResponse toResponse(BannerSummary banner) {
        return BannerResponse.builder()
                .id(banner.getId())
                .productId(banner.getProductId())
                .url(imageUrl(banner.getId()))
                .contentType(banner.getContentType())
                .fileName(banner.getFileName())
                .size(banner.getSize() == null ? 0L : banner.getSize())
                .positionX(positionOrDefault(banner.getPositionX()))
                .positionY(positionOrDefault(banner.getPositionY()))
                .orientation(orientationOrDefault(banner.getOrientation()))
                .createdOn(banner.getCreatedOn())
                .updatedOn(banner.getUpdatedOn())
                .build();
    }
}
