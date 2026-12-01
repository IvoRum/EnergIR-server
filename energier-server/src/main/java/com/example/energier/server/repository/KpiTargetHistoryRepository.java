package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiTargetHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface KpiTargetHistoryRepository extends JpaRepository<KpiTargetHistory, Long> {

    List<KpiTargetHistory> findAllByCompany_IdAndYearOrderByChangedAtDescIdDesc(
            Integer companyId, int year);

    /** Optional filters; results newest first. */
    @Query("""
            select h from KpiTargetHistory h
            where h.company.id = :companyId
              and (:year is null or h.year = :year)
              and (:month is null or h.month = :month)
              and (:code is null or h.code = :code)
            order by h.changedAt desc, h.id desc
            """)
    List<KpiTargetHistory> findHistory(
            @Param("companyId") Integer companyId,
            @Param("year") Integer year,
            @Param("month") Integer month,
            @Param("code") String code);
}
