package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiCategoryProductionGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface KpiCategoryProductionGroupRepository
        extends JpaRepository<KpiCategoryProductionGroup, Long> {

    List<KpiCategoryProductionGroup> findAllByCategory_IdOrderByIdAsc(Long categoryId);

    List<KpiCategoryProductionGroup> findAllByCategory_Company_Id(Integer companyId);

    void deleteAllByCategory_Id(Long categoryId);
}
