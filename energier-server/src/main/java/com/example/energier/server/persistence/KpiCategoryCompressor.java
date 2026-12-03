package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

/** Compressors selected as the air-output denominator for one KPI category. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "kpi_category_compressor",
        uniqueConstraints = @UniqueConstraint(columnNames = {"category_id", "compressor_id"}))
public class KpiCategoryCompressor {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_kpi_category_compressor_seq")
    @SequenceGenerator(name = "energir_kpi_category_compressor_seq",
            sequenceName = "energir_kpi_category_compressor_seq", allocationSize = 1)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private KpiCategory category;

    @ManyToOne(optional = false)
    @JoinColumn(name = "compressor_id", nullable = false)
    private Compressor compressor;
}
