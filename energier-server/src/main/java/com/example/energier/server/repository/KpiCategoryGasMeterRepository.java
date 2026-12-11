package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiCategoryGasMeter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface KpiCategoryGasMeterRepository extends JpaRepository<KpiCategoryGasMeter, Long> {

    List<KpiCategoryGasMeter> findAllByCategory_IdOrderByIdAsc(Long categoryId);

    List<KpiCategoryGasMeter> findAllByCategory_Company_Id(Integer companyId);

    void deleteAllByCategory_Id(Long categoryId);

    boolean existsByCategory_IdAndGasMeter_Id(Long categoryId, Integer meterId);
}
