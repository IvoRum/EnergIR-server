package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiCategoryTarget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface KpiCategoryTargetRepository extends JpaRepository<KpiCategoryTarget, Long> {

    List<KpiCategoryTarget> findAllByCategory_IdAndYear(Long categoryId, int year);

    Optional<KpiCategoryTarget> findByCategory_IdAndYearAndMonth(
            Long categoryId, int year, int month);

    List<KpiCategoryTarget> findAllByCategory_Company_IdAndYear(Integer companyId, int year);
}
