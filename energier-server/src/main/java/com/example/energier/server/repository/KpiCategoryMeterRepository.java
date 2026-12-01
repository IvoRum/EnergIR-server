package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiCategoryMeter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface KpiCategoryMeterRepository extends JpaRepository<KpiCategoryMeter, Long> {

    List<KpiCategoryMeter> findAllByCategory_IdOrderByIdAsc(Long categoryId);

    List<KpiCategoryMeter> findAllByCategory_Company_Id(Integer companyId);

    void deleteAllByCategory_Id(Long categoryId);

    boolean existsByCategory_IdAndMeter_Id(Long categoryId, Integer meterId);
}
