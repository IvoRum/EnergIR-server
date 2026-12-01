package com.example.energier.server.repository;

import com.example.energier.server.persistence.ElectricMeterVoltageReading;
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
public interface ElectricMeterVoltageReadingRepository
        extends JpaRepository<ElectricMeterVoltageReading, Long> {

    Optional<ElectricMeterVoltageReading> findByMeter_IdAndCreatedOn(Integer meterId, Instant createdOn);

    List<ElectricMeterVoltageReading> findByMeter_IdAndCreatedOnGreaterThanEqualAndCreatedOnLessThan(
            Integer meterId, Instant from, Instant to, Pageable pageable);

    @Query("""
            select v
            from ElectricMeterVoltageReading v
            where v.meter.id = :meterId
              and v.createdOn >= :from
              and v.createdOn < :to
            """)
    Page<ElectricMeterVoltageReading> findPageByMeterAndCreatedOnBetween(
            @Param("meterId") Integer meterId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);
}
