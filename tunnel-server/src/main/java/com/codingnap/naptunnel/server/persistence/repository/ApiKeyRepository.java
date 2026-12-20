package com.codingnap.naptunnel.server.persistence.repository;

import com.codingnap.naptunnel.server.persistence.entity.ApiKeyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiKeyRepository extends JpaRepository<ApiKeyEntity, UUID> {
    Optional<ApiKeyEntity> findByKeyHashAndActiveTrue(String keyHash);
    List<ApiKeyEntity> findByOwnerUserIdOrderByCreatedAtDesc(Long ownerUserId);
    Optional<ApiKeyEntity> findByIdAndOwnerUserId(UUID id, Long ownerUserId);
}
