package com.codingnap.naptunnel.server.persistence.repository;

import com.codingnap.naptunnel.server.persistence.entity.TunnelSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TunnelSessionRepository extends JpaRepository<TunnelSessionEntity, UUID> {

    List<TunnelSessionEntity> findTop50ByOrderByConnectedAtDesc();

    List<TunnelSessionEntity> findTop50ByApiKeyIdInOrderByConnectedAtDesc(Collection<UUID> apiKeyIds);

    Optional<TunnelSessionEntity> findByIdAndApiKeyIdIn(UUID id, Collection<UUID> apiKeyIds);

    @Modifying
    @Query("UPDATE TunnelSessionEntity s SET s.status = :newStatus, s.disconnectedAt = :now WHERE s.status = :oldStatus")
    int markAllWithStatusAs(
            @Param("oldStatus") String oldStatus,
            @Param("newStatus") String newStatus,
            @Param("now") Instant now
    );
}
