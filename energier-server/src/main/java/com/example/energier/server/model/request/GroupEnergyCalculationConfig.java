package com.example.energier.server.model.request;

import java.util.List;

/** A bounded declarative sum; no expressions, scripts or executable formulas. */
public record GroupEnergyCalculationConfig(Boolean enabled, List<Term> terms) {
    public enum Source { SOLAR_YIELD, ACTIVE_IMPORT, ACTIVE_EXPORT }
    public enum Operation { ADD, SUBTRACT }
    public record Term(Source source, Integer sourceId, Operation operation) {}
}
