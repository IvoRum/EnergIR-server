package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** One electric meter assigned to a client-defined KPI category. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "kpi_category_meter",
        uniqueConstraints = @UniqueConstraint(columnNames = {"category_id", "meter_id"})
)
public class KpiCategoryMeter {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_kpi_category_meter_seq")
    @SequenceGenerator(
            name = "energir_kpi_category_meter_seq",
            sequenceName = "energir_kpi_category_meter_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private KpiCategory category;

    @ManyToOne(optional = false)
    @JoinColumn(name = "meter_id", nullable = false)
    private ElectricMeter meter;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
