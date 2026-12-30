package com.example.energier.server.service;

import com.example.energier.server.model.request.CompleteLiveMeasurementRequest;
import com.example.energier.server.model.responce.LiveMeasurement;
import com.example.energier.server.model.responce.LiveMeasurementResponse;
import com.example.energier.server.persistence.LiveMeasurementRequest;
import com.example.energier.server.repository.ElectricMeterRepository;
import com.example.energier.server.repository.LiveMeasurementRequestRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional
@RequiredArgsConstructor
public class LiveMeasurementService {
    private final ElectricMeterRepository meters;
    private final LiveMeasurementRequestRepository requests;
    private final ObjectMapper json;
    private static final List<String> OPEN = List.of("PENDING", "READING");

    public LiveMeasurementResponse request(Integer companyId, Integer meterId) {
        var meter = meters.findScopedForUpdate(meterId, companyId).orElseThrow(() -> notFound());
        if (!meter.isActive() || Boolean.TRUE.equals(meter.getArchived())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Meter is inactive or archived");
        }
        if (meter.getAddress() == null || meter.getAddress() < 1 || meter.getAddress() > 247) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid Modbus address");
        }
        Instant now = Instant.now();
        var open = requests.findFirstByMeter_IdAndStatusInAndExpiresOnAfterOrderByRequestedOnDesc(meterId, OPEN, now);
        if (open.isPresent()) return response(open.get());
        var command = new LiveMeasurementRequest();
        command.setId(UUID.randomUUID().toString());
        command.setMeter(meter);
        command.setStatus("PENDING");
        command.setRequestedOn(now);
        command.setExpiresOn(now.plusSeconds(60));
        return response(requests.save(command));
    }

    public LiveMeasurementResponse get(Integer companyId, Integer meterId, String id) {
        var command = scoped(companyId, id);
        if (!Objects.equals(command.getMeter().getId(), meterId)) throw notFound();
        return response(command);
    }

    public LiveMeasurementResponse claim(Integer companyId, String edgeId) {
        var found = requests.claimable(companyId, edgeId, Instant.now(), PageRequest.of(0, 1));
        if (found.isEmpty()) return null;
        var command = found.get(0);
        // Recheck after obtaining the row lock, including concurrent claimers.
        if (!"PENDING".equals(command.getStatus()) || !command.getExpiresOn().isAfter(Instant.now())) return null;
        command.setStatus("READING");
        return response(command);
    }

    public LiveMeasurementResponse complete(Integer companyId, String edgeId, String id, CompleteLiveMeasurementRequest body) {
        var command = scoped(companyId, id);
        if (!Objects.equals(command.getMeter().getEdgeId(), edgeId)
                || !Objects.equals(command.getMeter().getEdgeMeterId(), body.edgeMeterId())) throw notFound();
        if (!command.getExpiresOn().isAfter(Instant.now()) || !"READING".equals(command.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Request expired or already completed");
        }
        if (body.error() != null) {
            command.setStatus("FAILED");
            command.setError("METER_READ_FAILED");
        } else {
            validate(body.measurement(), command);
            try {
                command.setMeasurementJson(json.writeValueAsString(body.measurement()));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Cannot serialize meter snapshot", e);
            }
            command.setStatus("COMPLETED");
        }
        return response(command);
    }

    private void validate(LiveMeasurement m, LiveMeasurementRequest command) {
        if (m == null || m.measuredOn() == null || m.completedOn() == null
                || m.measuredOn().isBefore(command.getRequestedOn().minusSeconds(5))
                || m.completedOn().isBefore(m.measuredOn())
                || m.completedOn().isAfter(Instant.now().plusSeconds(5))) throw badSnapshot();
        Double[] values = {m.voltageL1L2(), m.voltageL2L3(), m.voltageL3L1(), m.currentL1(), m.currentL2(),
                m.currentL3(), m.currentN(), m.activePowerL1Kw(), m.activePowerL2Kw(), m.activePowerL3Kw(),
                m.totalActivePowerKw(), m.totalPowerFactor(), m.averageImportPowerKw()};
        for (Double value : values) if (value == null || !Double.isFinite(value)) throw badSnapshot();
        for (int i = 0; i < 7; i++) if (values[i] < 0) throw badSnapshot();
        if (Math.abs(m.totalPowerFactor()) > 1) throw badSnapshot();
    }

    private LiveMeasurementRequest scoped(Integer companyId, String id) {
        return requests.findScopedForUpdate(id, companyId).orElseThrow(() -> notFound());
    }

    private LiveMeasurementResponse response(LiveMeasurementRequest command) {
        String status = command.getStatus();
        if (OPEN.contains(status) && !command.getExpiresOn().isAfter(Instant.now())) status = "TIMEOUT";
        LiveMeasurement measurement = null;
        if ("COMPLETED".equals(status)) {
            try {
                measurement = json.readValue(command.getMeasurementJson(), LiveMeasurement.class);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("Cannot deserialize meter snapshot", e);
            }
        }
        var meter = command.getMeter();
        return new LiveMeasurementResponse(command.getId(), meter.getId(), meter.getEdgeMeterId(), meter.getAddress(),
                status, command.getRequestedOn(), command.getExpiresOn(), measurement, command.getError());
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Meter request not found");
    }

    private ResponseStatusException badSnapshot() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or stale meter snapshot; check edge clock");
    }
}
