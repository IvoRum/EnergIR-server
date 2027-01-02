package com.example.energier.server;

import com.example.energier.server.model.request.*;
import com.example.energier.server.persistence.ElectricMeter;
import com.example.energier.server.repository.*;
import com.example.energier.server.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EdgeIngestionIsolationTests {
    @Test
    void foreignEdgeIdentifiersCannotReadOrWriteAnyReadingType() {
        var meters = mock(ElectricMeterRepository.class);
        var energy = mock(ElectricMeterEnergyReadingRepository.class);
        var voltage = mock(ElectricMeterVoltageReadingRepository.class);
        var amperage = mock(ElectricMeterAmperageReadingRepository.class);
        var devices = mock(DeviceRepository.class);
        var usage = mock(ElectricMeterEnergyUsageService.class);
        // A globally valid identifier is deliberately outside company 7.
        when(meters.findByEdgeIdAndEdgeMeterId("foreign-edge", 1))
                .thenReturn(Optional.of(new ElectricMeter()));
        when(meters.findByCompany_IdAndEdgeIdAndEdgeMeterId(7, "foreign-edge", 1))
                .thenReturn(Optional.empty());

        var e = CreateElectricMeterEnergyReadingRequest.builder().edgeId("foreign-edge").edgeMeterId(1).build();
        var v = CreateElectricMeterVoltageReadingRequest.builder().edgeId("foreign-edge").edgeMeterId(1).build();
        var a = CreateElectricMeterAmperageReadingRequest.builder().edgeId("foreign-edge").edgeMeterId(1).build();
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> new ElectricMeterEnergyReadingService(energy, meters, devices, usage).create(7, e)).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> new ElectricMeterVoltageReadingService(voltage, meters, devices).create(7, v)).getStatusCode().value());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> new ElectricMeterAmperageReadingService(amperage, meters, devices).create(7, a)).getStatusCode().value());
        verifyNoInteractions(energy, voltage, amperage, devices, usage);
        verify(meters, never()).findByEdgeIdAndEdgeMeterId(any(), any());
    }
}
