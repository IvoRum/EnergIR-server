package com.example.energier.server.model.responce;

import java.util.List;

public record SolarYieldImportResponse(int importedCount, int skippedCount, List<SolarPanelResponse> panels) {}
