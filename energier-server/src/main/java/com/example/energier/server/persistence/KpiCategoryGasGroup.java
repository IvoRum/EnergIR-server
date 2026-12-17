package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** A GAS group selected as the energy source of a KPI category. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "kpi_category_gas_group",
        uniqueConstraints = @UniqueConstraint(columnNames = {"category_id", "group_id"}))
public class KpiCategoryGasGroup {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_kpi_category_gas_group_seq")
    @SequenceGenerator(name = "energir_kpi_category_gas_group_seq",
            sequenceName = "energir_kpi_category_gas_group_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private KpiCategory category;

    @ManyToOne(optional = false)
    @JoinColumn(name = "group_id", nullable = false)
    private GroupNode gasGroup;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
