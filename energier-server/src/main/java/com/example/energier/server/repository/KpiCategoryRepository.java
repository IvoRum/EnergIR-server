package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface KpiCategoryRepository extends JpaRepository<KpiCategory, Long> {

    List<KpiCategory> findAllByCompany_IdOrderByIdAsc(Integer companyId);

    List<KpiCategory> findAllByCompany_IdAndArchivedFalseOrderByIdAsc(Integer companyId);

    Optional<KpiCategory> findByIdAndCompany_Id(Long id, Integer companyId);

    Optional<KpiCategory> findByCompany_IdAndCode(Integer companyId, String code);
}
