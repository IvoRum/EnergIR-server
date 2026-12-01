package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Append-only audit trail for KPI target changes.
 *
 * <p>One row per real change: CREATE the first time a target is set, UPDATE
 * when the value changes, CLEAR when the target is removed (set to zero), and
 * SEED when the ISO defaults are materialised. Rows are never updated or
 * deleted.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "kpi_target_history",
        indexes = @Index(
                name = "idx_kpi_target_history_lookup",
                columnList = "company_id, target_year, kpi_code, target_month")
)
public class KpiTargetHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_kpi_target_history_seq")
    @SequenceGenerator(
            name = "energir_kpi_target_history_seq",
            sequenceName = "energir_kpi_target_history_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    /** WATER, GAS or ELECTRICITY. Legacy electric category codes may also remain. */
    @Column(name = "kpi_code", nullable = false, length = 40)
    private String code;

    @Column(name = "target_year", nullable = false)
    private int year;

    @Column(name = "target_month", nullable = false)
    private int month;

    /** Null on the first CREATE. */
    @Column(name = "old_value")
    private Double oldValue;

    /** Null when the target was cleared. */
    @Column(name = "new_value")
    private Double newValue;

    @Column(name = "old_unit", length = 20)
    private String oldUnit;

    @Column(name = "new_unit", length = 20)
    private String newUnit;

    /** CREATE | UPDATE | CLEAR | SEED */
    @Column(name = "change_type", nullable = false, length = 10)
    private String changeType;

    @Column(name = "changed_by", length = 200)
    private String changedBy;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    @Column(name = "reason", length = 2000)
    private String reason;
}
