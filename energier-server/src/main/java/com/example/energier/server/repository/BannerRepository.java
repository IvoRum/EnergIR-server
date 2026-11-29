package com.example.energier.server.repository;

import com.example.energier.server.persistence.Banner;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BannerRepository extends JpaRepository<Banner, Integer> {

    Optional<Banner> findByIdAndCompany_Id(Integer id, Integer companyId);

    Optional<Banner> findByCompany_IdAndProduct_Id(Integer companyId, Integer productId);

    Optional<Banner> findByCompany_IdAndProductIsNull(Integer companyId);

    /** Banner id for a product, used to build the product response's bannerUrl. */
    @Query("""
            select b.id
            from Banner b
            where b.company.id = :companyId and b.productId = :productId
            """)
    Optional<Integer> findIdByProduct(
            @Param("companyId") Integer companyId,
            @Param("productId") Integer productId
    );

    /** Banner id for the company home page, used to build the company response's bannerUrl. */
    @Query("""
            select b.id
            from Banner b
            where b.company.id = :companyId and b.productId is null
            """)
    Optional<Integer> findHomeBannerId(@Param("companyId") Integer companyId);

    @Query("""
            select b.id as id,
                   b.productId as productId,
                   b.contentType as contentType,
                   b.fileName as fileName,
                   b.size as size,
                   b.createdOn as createdOn,
                   b.updatedOn as updatedOn
            from Banner b
            where b.company.id = :companyId
            order by b.id asc
            """)
    List<BannerSummary> findAllSummaries(@Param("companyId") Integer companyId);

    void deleteAllByProduct_Id(Integer productId);
}
