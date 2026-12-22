package com.codingnap.naptunnel.server.persistence.service;

import com.codingnap.naptunnel.server.persistence.entity.ApiKeyEntity;
import com.codingnap.naptunnel.server.persistence.repository.ApiKeyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ApiKeyService {

    private final ApiKeyRepository apiKeyRepository;

    public ApiKeyService(ApiKeyRepository apiKeyRepository) {
        this.apiKeyRepository = apiKeyRepository;
    }

    public record CreatedApiKey(ApiKeyEntity entity, String plaintextToken) {
    }

    @Transactional
    public CreatedApiKey createKey(String name, Integer maxTunnels) {
        return createKey(name, maxTunnels, null);
    }

    @Transactional
    public CreatedApiKey createKey(String name, Integer maxTunnels, Integer rateLimitRpm) {
        CreatedApiKey created = createKeyForUser(name, maxTunnels, null, null);
        if (rateLimitRpm != null) {
            validateRateLimitRpm(rateLimitRpm);
            created.entity().setRateLimitRpm(rateLimitRpm);
            apiKeyRepository.save(created.entity());
        }
        return created;
    }

    @Transactional
    public CreatedApiKey createKeyForUser(String name, Integer maxTunnels, Long ownerUserId, String ownerUsername) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("API key name must not be blank");
        }
        int limit = (maxTunnels != null && maxTunnels > 0) ? Math.min(maxTunnels, 10) : 3;
        String plaintext = TokenHashUtil.generateApiToken();
        String prefix = TokenHashUtil.extractPrefix(plaintext);
        String hash = TokenHashUtil.sha256Hex(plaintext);

        ApiKeyEntity entity = new ApiKeyEntity(
                UUID.randomUUID(), name.trim(), prefix, hash, limit, ownerUserId, ownerUsername);
        apiKeyRepository.save(entity);
        return new CreatedApiKey(entity, plaintext);
    }

    @Transactional
    public Optional<ApiKeyEntity> authenticate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        String hash = TokenHashUtil.sha256Hex(rawToken.trim());
        Optional<ApiKeyEntity> found = apiKeyRepository.findByKeyHashAndActiveTrue(hash);
        found.ifPresent(key -> {
            key.setLastUsedAt(Instant.now());
            apiKeyRepository.save(key);
        });
        return found;
    }

    @Transactional(readOnly = true)
    public List<ApiKeyEntity> listAll() {
        return apiKeyRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<ApiKeyEntity> listByOwner(Long ownerUserId) {
        return apiKeyRepository.findByOwnerUserIdOrderByCreatedAtDesc(ownerUserId);
    }

    @Transactional(readOnly = true)
    public List<UUID> listKeyIdsByOwner(Long ownerUserId) {
        return apiKeyRepository.findByOwnerUserIdOrderByCreatedAtDesc(ownerUserId).stream()
                .map(ApiKeyEntity::getId)
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean isOwnedBy(UUID keyId, Long ownerUserId) {
        return apiKeyRepository.findByIdAndOwnerUserId(keyId, ownerUserId).isPresent();
    }

    @Transactional
    public Optional<ApiKeyEntity> updateRateLimit(UUID id, Integer rateLimitRpm) {
        if (rateLimitRpm != null) {
            validateRateLimitRpm(rateLimitRpm);
        }
        Optional<ApiKeyEntity> opt = apiKeyRepository.findById(id);
        opt.ifPresent(entity -> {
            entity.setRateLimitRpm(rateLimitRpm);
            apiKeyRepository.save(entity);
        });
        return opt;
    }

    private static void validateRateLimitRpm(int rateLimitRpm) {
        if (rateLimitRpm <= 0 || rateLimitRpm > 100_000) {
            throw new IllegalArgumentException("rateLimitRpm must be between 1 and 100000");
        }
    }

    @Transactional
    public boolean revokeKey(UUID id) {
        Optional<ApiKeyEntity> opt = apiKeyRepository.findById(id);
        if (opt.isEmpty()) {
            return false;
        }
        ApiKeyEntity entity = opt.get();
        entity.setActive(false);
        apiKeyRepository.save(entity);
        return true;
    }

    @Transactional
    public boolean revokeKeyForOwner(UUID id, Long ownerUserId) {
        Optional<ApiKeyEntity> opt = apiKeyRepository.findByIdAndOwnerUserId(id, ownerUserId);
        if (opt.isEmpty()) {
            return false;
        }
        ApiKeyEntity entity = opt.get();
        entity.setActive(false);
        apiKeyRepository.save(entity);
        return true;
    }
}
