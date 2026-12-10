package com.example.energier.server.repository;

import com.example.energier.server.persistence.ElectricMeterEnergyReading;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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

    Optional<ElectricMeterEnergyReading> findFirstByMeter_IdAndCreatedOnGreaterThanEqualOrderByCreatedOnAsc(
            Integer meterId, Instant createdOn);

    List<ElectricMeterEnergyReading> findByMeter_IdAndCreatedOnGreaterThanEqualOrderByIdAsc(
            Integer meterId, Instant since, Pageable pageable);

    List<ElectricMeterEnergyReading> findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThanOrderByCreatedOnAsc(
            Integer meterId, Instant from, Instant to);

    @Query("""
            select r
            from ElectricMeterEnergyReading r
            where r.meter.id = :meterId
              and r.createdOn >= :from
              and r.createdOn < :to
            """)
    Page<ElectricMeterEnergyReading> findPageByMeterAndCreatedOnBetween(
            @Param("meterId") Integer meterId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    List<ElectricMeterEnergyReading> findByMeter_IdOrderByCreatedOnAsc(Integer meterId);

    /** Locks existing timestamps for this meter so import duplicate checks are atomic. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ElectricMeterEnergyReading r where r.meter.id = :meterId and r.createdOn in :instants")
    List<ElectricMeterEnergyReading> findForImport(
            @Param("meterId") Integer meterId,
            @Param("instants") java.util.Collection<Instant> instants);

    void deleteAllByMeter_Id(Integer meterId);
}
