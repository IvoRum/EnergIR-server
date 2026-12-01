package com.example.energier.server.repository;

import com.example.energier.server.persistence.ProductionRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProductionRecordRepository extends JpaRepository<ProductionRecord, Long> {
    List<ProductionRecord> findByProduct_IdOrderByRecordedOnDesc(Integer productId);

    List<ProductionRecord> findByProduct_IdOrderByRecordedOnAsc(Integer productId);

    Optional<ProductionRecord> findByIdAndProduct_Id(Long id, Integer productId);

    void deleteAllByProduct_Id(Integer productId);

    @Query("""
            select r
            from ProductionRecord r
            join fetch r.product p
            left join fetch p.group g
            where p.company.id = :companyId
              and r.recordedOn >= :from
              and r.recordedOn < :to
            """)
    List<ProductionRecord> findForCompanyBetween(
            @Param("companyId") Integer companyId,
            @Param("from") Instant from,
            @Param("to") Instant to);
}
