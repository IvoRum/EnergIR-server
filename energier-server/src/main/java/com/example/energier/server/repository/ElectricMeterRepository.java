package com.example.energier.server.repository;

import com.example.energier.server.persistence.ElectricMeter;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ElectricMeterRepository extends JpaRepository<ElectricMeter, Integer> {

    /** Edge ingestion looks a meter up without a company (edge ids are unique). */
    Optional<ElectricMeter> findByEdgeIdAndEdgeMeterId(String edgeId, Integer edgeMeterId);

    List<ElectricMeter> findAllByCompany_IdOrderByIdAsc(Integer companyId);

    Optional<ElectricMeter> findByIdAndCompany_Id(Integer id, Integer companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from ElectricMeter m where m.id = :id and m.company.id = :companyId")
    Optional<ElectricMeter> findScopedForUpdate(@Param("id") Integer id, @Param("companyId") Integer companyId);

    Optional<ElectricMeter> findByCompany_IdAndEdgeIdAndEdgeMeterId(
            Integer companyId, String edgeId, Integer edgeMeterId);

    /** Serialize company-wide imports so duplicate detection cannot race. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from ElectricMeter m where m.company.id = :companyId order by m.id")
    List<ElectricMeter> findAllByCompany_IdOrderByIdAscForUpdate(@Param("companyId") Integer companyId);
}
