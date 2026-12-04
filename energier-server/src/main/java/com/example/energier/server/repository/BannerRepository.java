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

    /** Banner reference for a product, used to build its bannerUrl and position. */
    @Query("""
            select b.id as id,
                   b.positionX as positionX,
                   b.positionY as positionY
            from Banner b
            where b.company.id = :companyId and b.productId = :productId
            """)
    Optional<BannerRef> findRefByProduct(
            @Param("companyId") Integer companyId,
            @Param("productId") Integer productId
    );

    /** Banner reference for the company home page. */
    @Query("""
            select b.id as id,
                   b.positionX as positionX,
                   b.positionY as positionY
            from Banner b
            where b.company.id = :companyId and b.productId is null
            """)
    Optional<BannerRef> findHomeRef(@Param("companyId") Integer companyId);

    @Query("""
            select b.id as id,
                   b.productId as productId,
                   b.contentType as contentType,
                   b.fileName as fileName,
                   b.size as size,
                   b.positionX as positionX,
                   b.positionY as positionY,
                   b.orientation as orientation,
                   b.createdOn as createdOn,
                   b.updatedOn as updatedOn
            from Banner b
            where b.company.id = :companyId
            order by b.id asc
            """)
    List<BannerSummary> findAllSummaries(@Param("companyId") Integer companyId);

    void deleteAllByProduct_Id(Integer productId);
}
