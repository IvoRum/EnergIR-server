package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiCategoryCompressor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface KpiCategoryCompressorRepository extends JpaRepository<KpiCategoryCompressor, Long> {
    @Query("""
            select link from KpiCategoryCompressor link
            join fetch link.category category
            join fetch link.compressor compressor
            where category.company.id = :companyId and compressor.company.id = :companyId
            order by link.id
            """)
    List<KpiCategoryCompressor> findForCompany(@Param("companyId") Integer companyId);

    List<KpiCategoryCompressor> findAllByCategory_IdOrderByIdAsc(Long categoryId);

    void deleteAllByCategory_Id(Long categoryId);

    void deleteAllByCompressor_Id(Integer compressorId);
}
