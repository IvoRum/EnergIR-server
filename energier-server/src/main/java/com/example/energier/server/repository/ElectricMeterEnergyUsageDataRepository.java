package com.example.energier.server.repository;

import com.example.energier.server.persistence.ElectricMeterEnergyUsageData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ElectricMeterEnergyUsageDataRepository
        extends JpaRepository<ElectricMeterEnergyUsageData, Long> {

    Optional<ElectricMeterEnergyUsageData> findByReading_Id(Long readingId);

    List<ElectricMeterEnergyUsageData> findByReading_IdIn(Collection<Long> readingIds);

    List<ElectricMeterEnergyUsageData> findByMeter_IdOrderByCreatedOnAsc(Integer meterId);

    void deleteAllByReading_Id(Long readingId);

    void deleteAllByMeter_Id(Integer meterId);
}
