package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "electric_meter",
        uniqueConstraints = @UniqueConstraint(columnNames = {"company_id", "edge_id", "edge_meter_id"})
)
public class ElectricMeter {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_electric_meter_seq")
    @SequenceGenerator(name = "energir_electric_meter_seq", sequenceName = "energir_electric_meter_seq", allocationSize = 1)
    private Integer id;

    /** The company (tenant) this meter belongs to. */
    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(name = "edge_id", nullable = false)
    private String edgeId;

    @Column(name = "edge_meter_id", nullable = false)
    private Integer edgeMeterId;

    @Column(nullable = false)
    private Integer address;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String manufacturer;

    @Column(nullable = false)
    private String model;

    @Column(nullable = false)
    private boolean active;

    /**
     * The company's main meter. At most one meter per company is flagged as
     * main; setting a meter as main clears the flag on the company's others.
     */
    @Column(name = "main")
    private Boolean main;

    /** Soft delete: archived meters keep their readings but leave the active list. */
    @Column(name = "archived")
    private Boolean archived;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
