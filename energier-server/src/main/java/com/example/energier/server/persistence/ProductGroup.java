package com.example.energier.server.persistence;

import com.example.energier.server.model.ProductionKpiGroup;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/** Product group (category) for production items. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(name = "product_group")
public class ProductGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_product_group_seq")
    @SequenceGenerator(name = "energir_product_group_seq", sequenceName = "energir_product_group_seq", allocationSize = 1)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(nullable = false)
    private String name;

    private String description;

    /** Hex color used by the dashboard, e.g. #f97316. */
    private String color;

    /**
     * Optional ISO 50001 production bucket. Products in an MKP-tagged group
     * count toward the MKP production denominator; UHT-tagged groups toward UHT.
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "kpi_group", length = 20)
    private ProductionKpiGroup kpiGroup;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
