package com.example.energier.server.persistence;

import com.example.energier.server.model.KpiCode;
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

    /**
     * ISO 50001 KPI category chosen by the client for this meter. Null means the
     * meter still counts in the total electricity KPI but has no per-meter KPI.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "kpi_category", length = 40)
    private KpiCode kpiCategory;

    /**
     * Optional multiplier applied to this meter's usage before it is returned
     * to the client. Null means no conversion (usage is sent unchanged).
     */
    @Column(name = "coefficient")
    private Double coefficient;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;

    /**
     * Applies this meter's coefficient to a usage value. Values are rounded to
     * six decimals so multiplied floats (e.g. 20 × 1.1) do not leak binary
     * rounding artefacts into the API.
     */
    public double applyCoefficient(double value) {
        return coefficient == null ? value : applyCoefficient(value, coefficient);
    }

    public static double applyCoefficient(double value, double coefficient) {
        return Math.round(value * coefficient * 1_000_000d) / 1_000_000d;
    }
}
