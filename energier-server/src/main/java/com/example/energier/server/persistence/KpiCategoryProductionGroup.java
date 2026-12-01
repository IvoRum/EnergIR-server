package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Optional production denominator for a KPI category. When no rows exist for a
 * category, the category uses total production.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "kpi_category_production_group",
        uniqueConstraints = @UniqueConstraint(columnNames = {"category_id", "product_group_id"})
)
public class KpiCategoryProductionGroup {

    @Id
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "energir_kpi_category_production_group_seq")
    @SequenceGenerator(
            name = "energir_kpi_category_production_group_seq",
            sequenceName = "energir_kpi_category_production_group_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private KpiCategory category;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_group_id", nullable = false)
    private ProductGroup productGroup;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
