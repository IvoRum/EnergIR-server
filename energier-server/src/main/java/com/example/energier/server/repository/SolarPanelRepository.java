package com.example.energier.server.repository;

import com.example.energier.server.persistence.SolarPanel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SolarPanelRepository extends JpaRepository<SolarPanel, Integer> {
    List<SolarPanel> findAllByCompany_IdOrderByIdAsc(Integer companyId);

    Optional<SolarPanel> findByIdAndCompany_Id(Integer id, Integer companyId);

    /** Serialize imports within one company, including duplicate detection. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from SolarPanel p where p.company.id = :companyId order by p.id")
    List<SolarPanel> findAllForYieldImport(@Param("companyId") Integer companyId);
}
