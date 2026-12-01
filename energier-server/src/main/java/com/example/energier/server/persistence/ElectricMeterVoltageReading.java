package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * One voltage sample from an electric meter.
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
        name = "electric_meter_voltage_reading",
        uniqueConstraints = @UniqueConstraint(columnNames = {"meter_id", "created_on"})
)
public class ElectricMeterVoltageReading {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_electric_meter_voltage_reading_seq")
    @SequenceGenerator(
            name = "energir_electric_meter_voltage_reading_seq",
            sequenceName = "energir_electric_meter_voltage_reading_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "meter_id", nullable = false)
    private ElectricMeter meter;

    @Column(name = "voltage_l1", nullable = false)
    private double voltageL1;

    @Column(name = "voltage_l2", nullable = false)
    private double voltageL2;

    @Column(name = "voltage_l3", nullable = false)
    private double voltageL3;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
