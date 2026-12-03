package com.example.energier.server.repository;

import com.example.energier.server.persistence.ElectricMeterAmperageReading;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface ElectricMeterAmperageReadingRepository
        extends JpaRepository<ElectricMeterAmperageReading, Long> {

    Optional<ElectricMeterAmperageReading> findByMeter_IdAndCreatedOn(Integer meterId, Instant createdOn);

    List<ElectricMeterAmperageReading> findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThan(
            Integer meterId, Instant from, Instant to, Pageable pageable);

    @Query("""
            select a
            from ElectricMeterAmperageReading a
            where a.meter.id = :meterId
              and a.createdOn >= :from
              and a.createdOn < :to
            """)
    Page<ElectricMeterAmperageReading> findPageByMeterAndCreatedOnBetween(
            @Param("meterId") Integer meterId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);
}
