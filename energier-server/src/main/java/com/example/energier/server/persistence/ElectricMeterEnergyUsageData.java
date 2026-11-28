package com.example.energier.server.persistence;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Energy used between two consecutive readings of an electric meter.
 *
 * <p>One row per {@link ElectricMeterEnergyReading}: every counter is the
 * positive difference between that reading and the reading immediately before
 * it ({@code current - previous}). The first reading of a meter has all-zero
 * usage because it has no baseline. Counters are stored in watts, like the
 * readings they are derived from.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Setter
@Table(name = "electric_meter_energy_usage_data")
public class ElectricMeterEnergyUsageData {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "energir_electric_meter_energy_usage_data_seq")
    @SequenceGenerator(
            name = "energir_electric_meter_energy_usage_data_seq",
            sequenceName = "energir_electric_meter_energy_usage_data_seq",
            allocationSize = 1)
    private Long id;

    /** The reading this usage was calculated for. */
    @OneToOne(optional = false)
    @JoinColumn(name = "reading_id", nullable = false)
    private ElectricMeterEnergyReading reading;

    @ManyToOne(optional = false)
    @JoinColumn(name = "meter_id", nullable = false)
    private ElectricMeter meter;

    @Column(name = "TotalActiveEnergyImportTariff1", nullable = false)
    private double totalActiveEnergyImportTariff1;

    @Column(name = "TotalActiveEnergyImportTariff2", nullable = false)
    private double totalActiveEnergyImportTariff2;

    @Column(name = "TotalActiveEnergyExportTariff1", nullable = false)
    private double totalActiveEnergyExportTariff1;

    @Column(name = "TotalActiveEnergyExportTariff2", nullable = false)
    private double totalActiveEnergyExportTariff2;

    @Column(name = "TotalReactiveEnergyImportTariff1", nullable = false)
    private double totalReactiveEnergyImportTariff1;

    @Column(name = "TotalReactiveEnergyImportTariff2", nullable = false)
    private double totalReactiveEnergyImportTariff2;

    @Column(name = "TotalReactiveEnergyExportTariff1", nullable = false)
    private double totalReactiveEnergyExportTariff1;

    @Column(name = "TotalReactiveEnergyExportTariff2", nullable = false)
    private double totalReactiveEnergyExportTariff2;

    @Column(name = "TotalApparentEnergyTariff1", nullable = false)
    private double totalApparentEnergyTariff1;

    @Column(name = "TotalApparentEnergyTariff2", nullable = false)
    private double totalApparentEnergyTariff2;

    /** Same instant as the reading this usage belongs to. */
    @Column(name = "created_on", nullable = false)
    private Instant createdOn;
}
