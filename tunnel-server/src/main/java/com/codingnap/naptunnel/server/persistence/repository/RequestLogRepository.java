package com.codingnap.naptunnel.server.persistence.repository;

import com.codingnap.naptunnel.server.persistence.entity.RequestLogEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface RequestLogRepository extends JpaRepository<RequestLogEntity, Long> {
    List<RequestLogEntity> findTop100BySessionIdOrderByCreatedAtDesc(UUID sessionId);

    Page<RequestLogEntity> findBySessionIdOrderByCreatedAtDesc(UUID sessionId, Pageable pageable);

    @Modifying
    @Query("DELETE FROM RequestLogEntity r WHERE r.createdAt < :cutoff")
    int deleteByCreatedAtBefore(@Param("cutoff") Instant cutoff);
}
