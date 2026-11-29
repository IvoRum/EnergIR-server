package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * The cost of one utility for one company in one calendar month.
 *
 * <p>There is at most one row per {@code (company, type, year, month)} so the
 * same month cannot be recorded twice for the same utility.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(
        name = "utility_cost",
        uniqueConstraints = @UniqueConstraint(columnNames = {"company_id", "type", "period_year", "period_month"})
)
public class UtilityCost {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_utility_cost_seq")
    @SequenceGenerator(name = "energir_utility_cost_seq", sequenceName = "energir_utility_cost_seq", allocationSize = 1)
    private Integer id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    /** electricity | water | gas */
    @Column(nullable = false)
    private String type;

    @Column(name = "period_year", nullable = false)
    private Integer year;

    /** 1 (January) .. 12 (December). */
    @Column(name = "period_month", nullable = false)
    private Integer month;

    /**
     * Price per unit for this month (for example per kWh or per m³), not the
     * total amount of the bill. Actual cost = usage × unitPrice.
     *
     * <p>The DB column is still named {@code amount} from the first version of
     * this table; the API field is {@code unitPrice}.</p>
     */
    @Column(name = "amount", nullable = false, precision = 14, scale = 4)
    private BigDecimal unitPrice;

    /**
     * Unit the price applies to: {@code kWh} for electricity, {@code MWh} for
     * gas (volume × heat value ÷ 1000), or one of the company's water units.
     */
    @Column(name = "unit", length = 32)
    private String unit;

    /**
     * Gas only: calorific (heat) value of the gas for this month. Null for
     * electricity and water.
     */
    @Column(name = "heat_value")
    private Double heatValue;

    @Column(name = "created_on", nullable = false)
    private Instant createdOn;

    @Column(name = "updated_on")
    private Instant updatedOn;
}
