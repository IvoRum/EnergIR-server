package com.example.energier.server.repository;

/** Banner id and focal position, without the image bytes. */
public interface BannerRef {

    Integer getId();

    Double getPositionX();

    Double getPositionY();
}
