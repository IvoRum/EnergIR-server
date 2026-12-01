package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** Append-only audit trail for client-defined KPI category targets. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "kpi_category_target_history",
        indexes = @Index(
                name = "idx_kpi_category_target_history_lookup",
                columnList = "category_id, target_year, target_month")
)
public class KpiCategoryTargetHistory {

    @Id
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "energir_kpi_category_target_history_seq")
    @SequenceGenerator(
            name = "energir_kpi_category_target_history_seq",
            sequenceName = "energir_kpi_category_target_history_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private KpiCategory category;

    @Column(name = "target_year", nullable = false)
    private int year;

    @Column(name = "target_month", nullable = false)
    private int month;

    @Column(name = "old_value")
    private Double oldValue;

    @Column(name = "new_value")
    private Double newValue;

    @Column(name = "old_unit", length = 20)
    private String oldUnit;

    @Column(name = "new_unit", length = 20)
    private String newUnit;

    /** CREATE | UPDATE | CLEAR */
    @Column(name = "change_type", nullable = false, length = 10)
    private String changeType;

    @Column(name = "changed_by", length = 200)
    private String changedBy;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    @Column(length = 2000)
    private String reason;
}
