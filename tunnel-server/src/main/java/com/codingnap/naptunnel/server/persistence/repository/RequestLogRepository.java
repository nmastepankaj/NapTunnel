package com.codingnap.naptunnel.server.persistence.repository;

import com.codingnap.naptunnel.server.persistence.entity.RequestLogEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RequestLogRepository extends JpaRepository<RequestLogEntity, Long> {
    List<RequestLogEntity> findTop100BySessionIdOrderByCreatedAtDesc(UUID sessionId);
}
