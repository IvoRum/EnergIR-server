package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** One gas meter assigned to a client-defined gas KPI category. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "kpi_category_gas_meter",
        uniqueConstraints = @UniqueConstraint(columnNames = {"category_id", "meter_id"})
)
public class KpiCategoryGasMeter {

    @Id
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "energir_kpi_category_gas_meter_seq")
    @SequenceGenerator(
            name = "energir_kpi_category_gas_meter_seq",
            sequenceName = "energir_kpi_category_gas_meter_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private KpiCategory category;

    @ManyToOne(optional = false)
    @JoinColumn(name = "meter_id", nullable = false)
    private GasMeter gasMeter;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
