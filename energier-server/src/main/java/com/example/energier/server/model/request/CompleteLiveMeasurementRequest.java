package com.example.energier.server.model.request;

import com.example.energier.server.model.responce.LiveMeasurement;

public record CompleteLiveMeasurementRequest(
        Integer edgeMeterId, LiveMeasurement measurement, String error
) {}
