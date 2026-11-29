package com.example.energier.server.repository;

import java.time.Instant;

/** Banner metadata without the image bytes, used when listing banners. */
public interface BannerSummary {

    Integer getId();

    Integer getProductId();

    String getContentType();

    String getFileName();

    Long getSize();

    Instant getCreatedOn();

    Instant getUpdatedOn();
}
