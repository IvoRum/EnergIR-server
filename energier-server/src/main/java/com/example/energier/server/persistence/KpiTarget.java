package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * One KPI target for a company, category, year and month.
 *
 * <p>A missing row falls back to the category's ISO 50001 default target. A
 * target value of zero means "no target" (the workbook has zero targets for
 * Priemno and Other).</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "kpi_target",
        uniqueConstraints = @UniqueConstraint(
                columnNames = {"company_id", "kpi_code", "target_year", "target_month"})
)
public class KpiTarget {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_kpi_target_seq")
    @SequenceGenerator(
            name = "energir_kpi_target_seq",
            sequenceName = "energir_kpi_target_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    /** WATER, GAS or ELECTRICITY. Stored as text so legacy rows stay readable. */
    @Column(name = "kpi_code", nullable = false, length = 40)
    private String code;

    @Column(name = "target_year", nullable = false)
    private int year;

    /** 1..12 */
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

    /** Username/email of the last user who changed this target. */
    @Column(name = "updated_by", length = 200)
    private String updatedBy;
}
