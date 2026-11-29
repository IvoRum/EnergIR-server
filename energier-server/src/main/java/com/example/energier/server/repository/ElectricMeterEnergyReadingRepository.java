package com.example.energier.server.repository;

import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface ElectricMeterEnergyReadingRepository extends JpaRepository<ElectricMeterEnergyReading, Long> {
    Optional<ElectricMeterEnergyReading> findByMeter_IdAndCreatedOn(Integer meterId, Instant createdOn);

    Optional<ElectricMeterEnergyReading> findByIdAndMeter_Id(Long id, Integer meterId);

    Optional<ElectricMeterEnergyReading> findFirstByMeter_IdOrderByCreatedOnDesc(Integer meterId);

    Optional<ElectricMeterEnergyReading> findFirstByMeter_IdAndCreatedOnLessThanOrderByCreatedOnDesc(
            Integer meterId, Instant createdOn);

    Optional<ElectricMeterEnergyReading> findFirstByMeter_IdAndCreatedOnGreaterThanOrderByCreatedOnAsc(
            Integer meterId, Instant createdOn);

    List<ElectricMeterEnergyReading> findByMeter_IdAndCreatedOnGreaterThanEqualOrderByIdAsc(
            Integer meterId, Instant since, Pageable pageable);

    List<ElectricMeterEnergyReading> findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThanOrderByCreatedOnAsc(
            Integer meterId, Instant from, Instant to);

    List<ElectricMeterEnergyReading> findByMeter_IdOrderByCreatedOnAsc(Integer meterId);

    void deleteAllByMeter_Id(Integer meterId);
}
