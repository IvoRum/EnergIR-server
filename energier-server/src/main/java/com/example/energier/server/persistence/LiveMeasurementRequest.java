package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name = "live_measurement_request", indexes = {
        @Index(name = "live_measurement_queue_idx", columnList = "status,expires_on,requested_on"),
        @Index(name = "live_measurement_meter_idx", columnList = "meter_id,requested_on")
})
@Getter @Setter @NoArgsConstructor
public class LiveMeasurementRequest {
    @Id
    private String id;
    @ManyToOne(optional = false)
    @JoinColumn(name = "meter_id", nullable = false)
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    private ElectricMeter meter;
    @Column(nullable = false)
    private String status;
    @Column(name = "requested_on", nullable = false)
    private Instant requestedOn;
    @Column(name = "expires_on", nullable = false)
    private Instant expiresOn;
    @Column(length = 8000)
    private String measurementJson;
    private String error;
}
