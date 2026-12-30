package com.example.energier.server.repository;

import com.example.energier.server.persistence.LiveMeasurementRequest;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface LiveMeasurementRequestRepository extends JpaRepository<LiveMeasurementRequest, String> {
    Optional<LiveMeasurementRequest> findFirstByMeter_IdAndStatusInAndExpiresOnAfterOrderByRequestedOnDesc(
            Integer meterId, List<String> statuses, Instant now);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from LiveMeasurementRequest r where r.id = :id and r.meter.company.id = :companyId")
    Optional<LiveMeasurementRequest> findScopedForUpdate(@Param("id") String id, @Param("companyId") Integer companyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from LiveMeasurementRequest r where r.meter.company.id = :companyId " +
            "and r.meter.edgeId = :edgeId and r.status = 'PENDING' and r.expiresOn > :now " +
            "and r.meter.active = true and (r.meter.archived = false or r.meter.archived is null) order by r.requestedOn")
    List<LiveMeasurementRequest> claimable(@Param("companyId") Integer companyId, @Param("edgeId") String edgeId,
                                         @Param("now") Instant now, Pageable page);
}
