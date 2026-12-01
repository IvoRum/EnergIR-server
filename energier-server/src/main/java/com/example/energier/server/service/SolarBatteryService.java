package com.example.energier.server.service;

import com.example.energier.server.model.request.CreateSolarBatteryRequest;
import com.example.energier.server.model.request.UpdateSolarBatteryRequest;
import com.example.energier.server.model.responce.SolarBatteryResponse;
import com.example.energier.server.persistence.Company;
import com.example.energier.server.persistence.SolarBattery;
import com.example.energier.server.persistence.SolarPanel;
import com.example.energier.server.repository.CompanyRepository;
import com.example.energier.server.repository.SolarBatteryRepository;
import com.example.energier.server.repository.SolarPanelRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Solar batteries and their many-to-many relation with solar arrays.
 *
 * <p>Group visibility follows the arrays: a battery connected to an array that
 * is a member of a solar group is returned inside that array's response, so the
 * group view shows the battery without a separate group membership.</p>
 */
@Service
@Transactional
@RequiredArgsConstructor
public class SolarBatteryService {

    private static final String UNIT = "kWh";
    private static final Set<String> STATUSES = Set.of("charging", "discharging", "idle", "offline");

    private final SolarBatteryRepository batteryRepository;
    private final SolarPanelRepository panelRepository;
    private final CompanyRepository companyRepository;

    public List<SolarBatteryResponse> getAll(Integer companyId, boolean archived, Integer arrayId) {
        List<SolarBattery> batteries = arrayId != null
                ? batteryRepository.findAllByCompany_IdAndArrays_IdOrderByIdAsc(companyId, arrayId)
                : batteryRepository.findAllByCompany_IdOrderByIdAsc(companyId);

        return batteries.stream()
                .filter(battery -> Boolean.TRUE.equals(battery.getArchived()) == archived)
                .map(this::toResponse)
                .toList();
    }

    public SolarBatteryResponse getById(Integer companyId, Integer id) {
        return toResponse(findBattery(companyId, id));
    }

    public SolarBatteryResponse create(Integer companyId, CreateSolarBatteryRequest request) {
        Company company = companyRepository.findById(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company not found"));

        double capacity = positiveOrZero(request.getCapacity(), "Capacity");
        double currentCharge = positiveOrZero(request.getCurrentCharge(), "Current charge");
        requireChargeWithinCapacity(currentCharge, capacity);
        double stateOfCharge = resolveStateOfCharge(
                request.getStateOfCharge(), currentCharge, capacity);
        Instant now = Instant.now();

        SolarBattery battery = SolarBattery.builder()
                .company(company)
                .name(requireText(request.getName(), "Battery name"))
                .description(trimToNull(request.getDescription()))
                .location(trimToNull(request.getLocation()))
                .manufacturer(trimToNull(request.getManufacturer()))
                .model(trimToNull(request.getModel()))
                .capacity(capacity)
                .currentCharge(currentCharge)
                .stateOfCharge(stateOfCharge)
                .status(resolveStatus(request.getStatus()))
                .installDate(parseDate(request.getInstallDate()))
                .lastUpdated(now)
                .archived(false)
                .createdOn(now)
                .arrays(resolveArrays(companyId, request.getArrayIds()))
                .build();

        return toResponse(batteryRepository.save(battery));
    }

    public SolarBatteryResponse update(Integer companyId, Integer id, UpdateSolarBatteryRequest request) {
        SolarBattery battery = findBattery(companyId, id);
        boolean changed = false;
        boolean chargeChanged = false;

        if (request.getName() != null) {
            battery.setName(requireText(request.getName(), "Battery name"));
            changed = true;
        }
        if (request.getDescription() != null) {
            battery.setDescription(trimToNull(request.getDescription()));
            changed = true;
        }
        if (request.getLocation() != null) {
            battery.setLocation(trimToNull(request.getLocation()));
            changed = true;
        }
        if (request.getManufacturer() != null) {
            battery.setManufacturer(trimToNull(request.getManufacturer()));
            changed = true;
        }
        if (request.getModel() != null) {
            battery.setModel(trimToNull(request.getModel()));
            changed = true;
        }
        if (request.getCapacity() != null) {
            battery.setCapacity(positiveOrZero(request.getCapacity(), "Capacity"));
            changed = true;
            chargeChanged = true;
        }
        if (request.getCurrentCharge() != null) {
            battery.setCurrentCharge(positiveOrZero(request.getCurrentCharge(), "Current charge"));
            changed = true;
            chargeChanged = true;
        }
        if (request.getStatus() != null) {
            battery.setStatus(resolveStatus(request.getStatus()));
            changed = true;
        }
        if (request.getInstallDate() != null) {
            battery.setInstallDate(parseDate(request.getInstallDate()));
            changed = true;
        }
        if (request.getArrayIds() != null) {
            Set<SolarPanel> arrays = resolveArrays(companyId, request.getArrayIds());
            if (battery.getArrays() == null) {
                battery.setArrays(new LinkedHashSet<>());
            }
            battery.getArrays().clear();
            battery.getArrays().addAll(arrays);
            changed = true;
        }
        if (request.getStateOfCharge() != null) {
            changed = true;
        }

        if (!changed) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No fields to update");
        }

        requireChargeWithinCapacity(battery.getCurrentCharge(), battery.getCapacity());
        if (request.getStateOfCharge() != null) {
            battery.setStateOfCharge(resolveStateOfCharge(
                    request.getStateOfCharge(), battery.getCurrentCharge(), battery.getCapacity()));
        } else if (chargeChanged) {
            battery.setStateOfCharge(resolveStateOfCharge(
                    null, battery.getCurrentCharge(), battery.getCapacity()));
        }
        battery.setLastUpdated(Instant.now());

        return toResponse(batteryRepository.save(battery));
    }

    public SolarBatteryResponse setArchived(Integer companyId, Integer id, boolean archived) {
        SolarBattery battery = findBattery(companyId, id);
        battery.setArchived(archived);
        battery.setLastUpdated(Instant.now());
        return toResponse(batteryRepository.save(battery));
    }

    public void delete(Integer companyId, Integer id) {
        batteryRepository.delete(findBattery(companyId, id));
    }

    /** Connects a battery to an array; idempotent. */
    public SolarBatteryResponse attachArray(Integer companyId, Integer batteryId, Integer panelId) {
        SolarBattery battery = findBattery(companyId, batteryId);
        SolarPanel panel = findPanel(companyId, panelId);
        if (arraysOf(battery).stream().noneMatch(array -> array.getId().equals(panel.getId()))) {
            arraysOf(battery).add(panel);
            battery.setLastUpdated(Instant.now());
            batteryRepository.save(battery);
        }
        return toResponse(battery);
    }

    /** Disconnects a battery from an array; idempotent. */
    public SolarBatteryResponse detachArray(Integer companyId, Integer batteryId, Integer panelId) {
        SolarBattery battery = findBattery(companyId, batteryId);
        findPanel(companyId, panelId);
        arraysOf(battery).removeIf(array -> array.getId().equals(panelId));
        battery.setLastUpdated(Instant.now());
        return toResponse(batteryRepository.save(battery));
    }

    /** Active batteries connected to one array, for that array's group display. */
    @Transactional(readOnly = true)
    public List<SolarBatteryResponse> forPanel(Integer panelId) {
        return batteryRepository.findAllByArrays_Id(panelId).stream()
                .filter(battery -> !Boolean.TRUE.equals(battery.getArchived()))
                .sorted(Comparator
                        .comparing(SolarBattery::getName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(SolarBattery::getId))
                .map(this::toResponse)
                .toList();
    }

    /** Removes a deleted array from every battery before the panel row is removed. */
    public void detachPanel(SolarPanel panel) {
        for (SolarBattery battery : batteryRepository.findAllByArrays_Id(panel.getId())) {
            arraysOf(battery).removeIf(array -> array.getId().equals(panel.getId()));
            batteryRepository.save(battery);
        }
        batteryRepository.flush();
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private SolarBattery findBattery(Integer companyId, Integer id) {
        return batteryRepository.findByIdAndCompany_Id(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Solar battery with id " + id + " not found"));
    }

    private SolarPanel findPanel(Integer companyId, Integer id) {
        return panelRepository.findByIdAndCompany_Id(id, companyId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Solar array with id " + id + " not found"));
    }

    private Set<SolarPanel> arraysOf(SolarBattery battery) {
        if (battery.getArrays() == null) {
            battery.setArrays(new LinkedHashSet<>());
        }
        return battery.getArrays();
    }

    private Set<SolarPanel> resolveArrays(Integer companyId, List<Integer> arrayIds) {
        Set<SolarPanel> arrays = new LinkedHashSet<>();
        if (arrayIds == null) return arrays;

        for (Integer arrayId : new LinkedHashSet<>(arrayIds)) {
            if (arrayId == null || arrayId <= 0) continue;
            arrays.add(findPanel(companyId, arrayId));
        }
        return arrays;
    }

    private void requireChargeWithinCapacity(double currentCharge, double capacity) {
        if (capacity > 0 && currentCharge > capacity) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Current charge cannot exceed capacity");
        }
    }

    private double resolveStateOfCharge(Double requested, double currentCharge, double capacity) {
        if (requested != null) {
            if (!Double.isFinite(requested) || requested < 0 || requested > 100) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "State of charge must be between 0 and 100");
            }
            return requested;
        }
        if (capacity <= 0) return 0;
        return Math.min(100, Math.max(0, (currentCharge / capacity) * 100));
    }

    private String resolveStatus(String status) {
        String normalized = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) return "idle";
        if (!STATUSES.contains(normalized)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "status must be one of: charging, discharging, idle, offline");
        }
        return normalized;
    }

    private double positiveOrZero(Double value, String field) {
        if (value == null) return 0;
        if (!Double.isFinite(value) || value < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " cannot be negative");
        }
        return value;
    }

    private String requireText(String value, String field) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " is required");
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid install date");
        }
    }

    private String relativeTime(Instant instant) {
        if (instant == null) return "No updates";
        long minutes = ChronoUnit.MINUTES.between(instant, Instant.now());
        if (minutes < 1) return "just now";
        if (minutes < 60) return minutes + " min ago";
        long hours = minutes / 60;
        if (hours < 24) return hours + (hours == 1 ? " hour ago" : " hours ago");
        long days = hours / 24;
        if (days < 30) return days + (days == 1 ? " day ago" : " days ago");
        return instant.atZone(ZoneId.systemDefault()).toLocalDate().toString();
    }

    private SolarBatteryResponse toResponse(SolarBattery battery) {
        List<SolarPanel> arrays = new ArrayList<>(arraysOf(battery));
        arrays.sort(Comparator
                .comparing(SolarPanel::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(SolarPanel::getId));

        String installDate = battery.getInstallDate() != null
                ? battery.getInstallDate().toString()
                : battery.getCreatedOn().atZone(ZoneId.systemDefault()).toLocalDate().toString();

        return SolarBatteryResponse.builder()
                .id(battery.getId())
                .archived(Boolean.TRUE.equals(battery.getArchived()))
                .name(battery.getName())
                .description(battery.getDescription())
                .location(battery.getLocation())
                .manufacturer(battery.getManufacturer())
                .model(battery.getModel())
                .capacity(battery.getCapacity())
                .currentCharge(battery.getCurrentCharge())
                .stateOfCharge(battery.getStateOfCharge())
                .unit(UNIT)
                .status(battery.getStatus())
                .installDate(installDate)
                .lastUpdated(relativeTime(battery.getLastUpdated()))
                .arrayIds(arrays.stream().map(SolarPanel::getId).toList())
                .arrayNames(arrays.stream().map(SolarPanel::getName).toList())
                .createdOn(battery.getCreatedOn())
                .build();
    }
}
