package com.example.energier.server.model.responce;

import java.time.Instant;

public record LiveMeasurementResponse(
        String id, Integer meterId, Integer edgeMeterId, Integer address,
        String status, Instant requestedOn, Instant expiresOn,
        LiveMeasurement measurement, String error
) {}
