package com.codingnap.naptunnel.server.persistence.repository;

import com.codingnap.naptunnel.server.persistence.entity.ReservedSubdomainEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReservedSubdomainRepository extends JpaRepository<ReservedSubdomainEntity, UUID> {
    Optional<ReservedSubdomainEntity> findBySubdomain(String subdomain);
    List<ReservedSubdomainEntity> findByApiKeyId(UUID apiKeyId);
    List<ReservedSubdomainEntity> findByApiKeyIdInOrderByCreatedAtDesc(Collection<UUID> apiKeyIds);
    long countByApiKeyIdIn(Collection<UUID> apiKeyIds);
}
