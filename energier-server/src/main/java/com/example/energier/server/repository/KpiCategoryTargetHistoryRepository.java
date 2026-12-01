package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiCategoryTargetHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface KpiCategoryTargetHistoryRepository
        extends JpaRepository<KpiCategoryTargetHistory, Long> {

    List<KpiCategoryTargetHistory> findAllByCategory_IdOrderByChangedAtDescIdDesc(Long categoryId);

    @Query("""
            select h
            from KpiCategoryTargetHistory h
            where h.category.id = :categoryId
              and (:year is null or h.year = :year)
              and (:month is null or h.month = :month)
            order by h.changedAt desc, h.id desc
            """)
    List<KpiCategoryTargetHistory> findHistory(
            @Param("categoryId") Long categoryId,
            @Param("year") Integer year,
            @Param("month") Integer month);
}
