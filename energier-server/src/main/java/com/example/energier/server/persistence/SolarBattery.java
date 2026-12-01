package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A solar battery owned by a company.
 *
 * <p>A battery can be connected to many solar arrays ({@link SolarPanel}) and an
 * array can have many batteries. Group visibility is derived from the arrays:
 * when an array is a member of a solar group, every battery connected to that
 * array belongs to the group view as well.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(name = "solar_battery")
public class SolarBattery {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_solar_battery_seq")
    @SequenceGenerator(name = "energir_solar_battery_seq", sequenceName = "energir_solar_battery_seq", allocationSize = 1)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(nullable = false)
    private String name;

    @Column(length = 2000)
    private String description;

    private String location;

    private String manufacturer;

    private String model;

    /** Usable capacity in kWh. */
    @Column(nullable = false)
    private double capacity;

    /** Energy currently stored, in kWh. */
    @Column(name = "current_charge", nullable = false)
    private double currentCharge;

    /** Charge level as a percentage of capacity (0–100). */
    @Column(name = "state_of_charge", nullable = false)
    private double stateOfCharge;

    /** charging | discharging | idle | offline */
    @Column(nullable = false)
    private String status;

    @Column(name = "install_date")
    private LocalDate installDate;

    @Column(name = "last_updated")
    private Instant lastUpdated;

    /** Soft delete: archived batteries stay linked but leave the active list. */
    @Column(name = "archived")
    private Boolean archived;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;

    @Builder.Default
    @ManyToMany
    @JoinTable(
            name = "solar_battery_array",
            joinColumns = @JoinColumn(name = "battery_id"),
            inverseJoinColumns = @JoinColumn(name = "panel_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"battery_id", "panel_id"})
    )
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Set<SolarPanel> arrays = new LinkedHashSet<>();
}
