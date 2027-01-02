package com.example.energier.server.model.request;

import com.example.energier.server.model.responce.LiveMeasurement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CompleteLiveMeasurementRequest(
        @Positive Integer edgeMeterId,
        @Valid LiveMeasurement measurement,
        @Size(max = 64) String error
) {}
