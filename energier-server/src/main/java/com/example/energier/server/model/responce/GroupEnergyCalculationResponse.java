package com.example.energier.server.model.responce;

import com.example.energier.server.model.request.GroupEnergyCalculationConfig;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDate;
import java.util.List;

public record GroupEnergyCalculationResponse(
        Integer groupId, boolean enabled, String status,
        @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate from,
        @JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate to,
        String zone, Double totalKwh, List<Component> components, List<Day> daily) {
    public record Component(GroupEnergyCalculationConfig.Term term, String name, Double kwh,
                            Double contributionKwh, String issue, int recordedDays) {}
    public record Day(@JsonFormat(shape = JsonFormat.Shape.STRING) LocalDate date, Double kwh) {}
    public record SourceOption(String kind, Integer id, String name) {}
    public record Settings(GroupEnergyCalculationConfig config, List<SourceOption> sources) {}
}
