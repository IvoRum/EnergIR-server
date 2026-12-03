package com.example.energier.server.repository;

import com.example.energier.server.persistence.CompressorReading;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.time.Instant;

@Repository
public interface CompressorReadingRepository extends JpaRepository<CompressorReading, Long> {
    List<CompressorReading> findByCompressor_IdOrderByRecordedOnDesc(Integer compressorId);

    List<CompressorReading> findByCompressor_IdOrderByRecordedOnAsc(Integer compressorId);

    Optional<CompressorReading> findByIdAndCompressor_Id(Long id, Integer compressorId);

    void deleteAllByCompressor_Id(Integer compressorId);

    @Query("""
            select reading from CompressorReading reading
            join fetch reading.compressor compressor
            where compressor.company.id = :companyId
              and reading.recordedOn >= :from and reading.recordedOn < :to
            """)
    List<CompressorReading> findForCompanyBetween(
            @Param("companyId") Integer companyId,
            @Param("from") Instant from,
            @Param("to") Instant to);
}
