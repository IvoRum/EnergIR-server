package com.example.energier.server.repository;

import com.example.energier.server.persistence.KpiTarget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface KpiTargetRepository extends JpaRepository<KpiTarget, Long> {

    List<KpiTarget> findAllByCompany_IdAndYear(Integer companyId, int year);

    Optional<KpiTarget> findByCompany_IdAndCodeAndYearAndMonth(
            Integer companyId, String code, int year, int month);
}
