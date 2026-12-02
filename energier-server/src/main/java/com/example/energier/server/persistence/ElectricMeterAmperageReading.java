package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * One phase amperage sample from an electric meter.
 *
 * <p>The three phase values are stored exactly as the edge device sent them;
 * the server performs no scaling, rounding or other calculation on them.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "electric_meter_amperage_reading",
        uniqueConstraints = @UniqueConstraint(columnNames = {"meter_id", "created_on"})
)
public class ElectricMeterAmperageReading {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_electric_meter_amperage_reading_seq")
    @SequenceGenerator(
            name = "energir_electric_meter_amperage_reading_seq",
            sequenceName = "energir_electric_meter_amperage_reading_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "meter_id", nullable = false)
    private ElectricMeter meter;

    @Column(name = "amperage_l1", nullable = false)
    private double amperageL1;

    @Column(name = "amperage_l2", nullable = false)
    private double amperageL2;

    @Column(name = "amperage_l3", nullable = false)
    private double amperageL3;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
