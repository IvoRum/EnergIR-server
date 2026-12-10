package com.example.energier.server.model.responce;

import java.util.List;
import java.util.Map;

public record ImportElectricMeterReadingsResponse(
        int importedCount,
        int skippedCount,
        Map<String, Integer> unmatchedMeters,
        List<ResolvedImportMeter> matchedMeters
) {}
