package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiCategoryGasGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface KpiCategoryGasGroupRepository extends JpaRepository<KpiCategoryGasGroup, Long> {
    List<KpiCategoryGasGroup> findAllByCategory_IdOrderByIdAsc(Long categoryId);
    List<KpiCategoryGasGroup> findAllByCategory_Company_Id(Integer companyId);
    void deleteAllByCategory_Id(Long categoryId);
}
