package com.example.energier.server.model.responce;

import java.time.Instant;

/** Meter values, not usage coefficients. All power fields are already in kW. */
public record LiveMeasurement(
        Instant measuredOn, Instant completedOn,
        Double voltageL1L2, Double voltageL2L3, Double voltageL3L1,
        Double currentL1, Double currentL2, Double currentL3, Double currentN,
        Double activePowerL1Kw, Double activePowerL2Kw, Double activePowerL3Kw,
        Double totalActivePowerKw, Double totalPowerFactor, Double averageImportPowerKw
) {}
