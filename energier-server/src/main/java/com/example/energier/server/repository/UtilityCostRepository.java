package com.example.energier.server.repository;

import com.example.energier.server.persistence.UtilityCost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UtilityCostRepository extends JpaRepository<UtilityCost, Integer> {

    List<UtilityCost> findAllByCompany_IdOrderByYearDescMonthDescIdDesc(Integer companyId);

    Optional<UtilityCost> findByIdAndCompany_Id(Integer id, Integer companyId);

    Optional<UtilityCost> findByCompany_IdAndTypeAndYearAndMonth(
            Integer companyId, String type, Integer year, Integer month);

    boolean existsByCompany_IdAndTypeAndYearAndMonth(
            Integer companyId, String type, Integer year, Integer month);
}
