package com.example.energier.server.controller;


import jakarta.validation.Valid;
import com.example.energier.server.model.request.SetBannerPositionRequest;
import com.example.energier.server.model.responce.BannerResponse;
import com.example.energier.server.persistence.Banner;
import com.example.energier.server.service.BannerService;
import com.example.energier.server.service.CompanyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Banner images for a company: one per product and one for the home page.
 *
 * <p>A banner without a {@code productId} is the company's home-page banner.
 * Uploading replaces the existing banner for that target.</p>
 */
@RestController
@RequestMapping("/api/v1/banners")
@RequiredArgsConstructor
public class BannerController {

    private final BannerService bannerService;
    private final CompanyService companyService;

    /** Metadata for every banner of the authenticated user's company. */
    @GetMapping
    public ResponseEntity<List<BannerResponse>> getAll(Authentication authentication) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(bannerService.getAll(companyId));
    }

    @GetMapping("/{id}")
    public ResponseEntity<BannerResponse> getById(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(bannerService.getById(companyId, id));
    }

    /**
     * Creates or replaces a banner image.
     *
     * <p>Send {@code productId} to set a product's banner, or omit it to set
     * the company home-page banner.</p>
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<BannerResponse> upload(
            Authentication authentication,
            @RequestParam("file") MultipartFile file,
            @RequestParam(name = "productId", required = false) Integer productId,
            @RequestParam(name = "positionX", required = false) Double positionX,
            @RequestParam(name = "positionY", required = false) Double positionY,
            @RequestParam(name = "orientation", required = false) String orientation
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(bannerService.upload(companyId, productId, positionX, positionY, orientation, file));
    }

    /** Moves the banner's focal point without replacing the image. */
    @PutMapping("/{id}/position")
    public ResponseEntity<BannerResponse> updatePosition(
            Authentication authentication,
            @PathVariable Integer id,
            @Valid @RequestBody SetBannerPositionRequest request
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        return ResponseEntity.ok(bannerService.updatePosition(
                companyId, id, request.getPositionX(), request.getPositionY()));
    }

    /** Raw image bytes. Use the {@code url} returned by the other endpoints. */
    @GetMapping("/{id}/image")
    public ResponseEntity<byte[]> getImage(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        Banner banner = bannerService.getImage(companyId, id);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(banner.getContentType()));
        headers.setContentLength(banner.getData().length);
        // The URL stays the same when a banner is replaced, so let the browser
        // revalidate instead of serving a stale image from its cache.
        headers.setCacheControl("private, no-cache");
        headers.set("X-Content-Type-Options", "nosniff");
        if (banner.getFileName() != null) {
            headers.setContentDisposition(ContentDisposition.inline()
                    .filename(banner.getFileName(), StandardCharsets.UTF_8)
                    .build());
        }

        return new ResponseEntity<>(banner.getData(), headers, HttpStatus.OK);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            Authentication authentication,
            @PathVariable Integer id
    ) {
        Integer companyId = companyService.requireCompanyId(authentication.getName());
        bannerService.delete(companyId, id);
        return ResponseEntity.noContent().build();
    }
}
