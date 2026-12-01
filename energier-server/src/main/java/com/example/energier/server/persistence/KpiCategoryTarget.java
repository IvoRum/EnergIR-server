package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** One target for a client-defined KPI category. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "kpi_category_target",
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"category_id", "target_year", "target_month"})
)
public class KpiCategoryTarget {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_kpi_category_target_seq")
    @SequenceGenerator(
            name = "energir_kpi_category_target_seq",
            sequenceName = "energir_kpi_category_target_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private KpiCategory category;

    @Column(name = "target_year", nullable = false)
    private int year;

    @Column(name = "target_month", nullable = false)
    private int month;

    @Column(name = "target_value", nullable = false)
    private double targetValue;

    @Column(length = 20)
    private String unit;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;

    @Column(name = "updated_on", nullable = false)
    private Instant updatedOn;

    @Column(name = "updated_by", length = 200)
    private String updatedBy;
}
