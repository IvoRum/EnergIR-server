package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** A solar power reading or an explicitly unit-labelled daily energy yield. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(name = "solar_reading")
public class SolarReading {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_solar_reading_seq")
    @SequenceGenerator(name = "energir_solar_reading_seq", sequenceName = "energir_solar_reading_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "panel_id", nullable = false)
    private SolarPanel panel;

    /** Measured value; the legacy column name is retained for compatibility. */
    @Column(name = "power_output", nullable = false)
    private double powerOutput;

    /** Null on legacy power readings; energy yield imports explicitly store kWh. */
    private String unit;

    /** One daily yield per inverter; nullable for non-imported readings. */
    @Column(name = "import_key", unique = true)
    private String importKey;

    @Column(name = "import_source")
    private String importSource;

    /** Irradiance in W/m², when the device reports it. */
    private Double irradiance;

    @Column(name = "recorded_on", nullable = false)
    private Instant recordedOn;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
