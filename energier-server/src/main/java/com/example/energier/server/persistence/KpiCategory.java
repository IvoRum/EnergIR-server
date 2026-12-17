package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * A client-defined KPI category. Electric meters are assigned through
 * {@link KpiCategoryMeter}, gas meters through {@link KpiCategoryGasMeter};
 * production groups may be selected through
 * {@link KpiCategoryProductionGroup}. If no production groups are selected,
 * total production is used.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "kpi_category",
        uniqueConstraints = @UniqueConstraint(columnNames = {"company_id", "code"})
)
public class KpiCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_kpi_category_seq")
    @SequenceGenerator(
            name = "energir_kpi_category_seq",
            sequenceName = "energir_kpi_category_seq",
            allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    /** Stable slug chosen by the client, unique inside the company. */
    @Column(nullable = false, length = 80)
    private String code;

    @Column(nullable = false, length = 200)
    private String name;

    /** kWh/kg for electric categories. */
    @Column(nullable = false, length = 20)
    private String unit;

    @Column(nullable = false)
    private Boolean archived;

    /** Soft delete: hidden from KPI but kept in the deleted tab for restore. */
    @Column(name = "deleted")
    private Boolean deleted;

    /** ELECTRICITY, GAS or COMPRESSED_AIR. Null on legacy rows means ELECTRICITY. */
    @Column(name = "kind", length = 32)
    private String kind;

    /** GAS only: METERS (also legacy null), GROUPS or COEFFICIENT. */
    @Column(name = "gas_source", length = 32)
    private String gasSource;

    /** COEFFICIENT mode: multiply the single selected reference meter by this value. */
    @Column(name = "gas_coefficient")
    private Double gasCoefficient;

    /** Shows this category's air KPI in the Compressors workspace. */
    @Column(name = "compressor_kpi_enabled")
    private Boolean compressorKpiEnabled;

    /** Meter for this category's kWh/m3 intensity; null means the company main meter. */
    @ManyToOne(optional = true)
    @JoinColumn(name = "compressor_kpi_electric_meter_id")
    private ElectricMeter compressorKpiElectricMeter;

    @Column(name = "created_by", length = 200)
    private String createdBy;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;

    @Column(name = "updated_on", nullable = false)
    private Instant updatedOn;
}
