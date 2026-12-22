package com.codingnap.naptunnel.server.persistence.service;

import com.codingnap.naptunnel.server.persistence.entity.AccountQuotaEntity;
import com.codingnap.naptunnel.server.persistence.entity.ApiKeyEntity;
import com.codingnap.naptunnel.server.persistence.entity.ReservedSubdomainEntity;
import com.codingnap.naptunnel.server.persistence.repository.ApiKeyRepository;
import com.codingnap.naptunnel.server.persistence.repository.ReservedSubdomainRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class SubdomainService {

    private static final Pattern VALID_SUBDOMAIN = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");
    private static final Set<String> RESERVED_SYSTEM_SUBDOMAINS = Set.of(
            "www", "api", "admin", "tunnel", "naptunnel", "mail", "smtp", "ftp", "status", "docs", "codingnap"
    );

    private final ReservedSubdomainRepository reservedSubdomainRepository;
    private final ApiKeyRepository apiKeyRepository;
    private final AccountQuotaService accountQuotaService;

    public SubdomainService(
            ReservedSubdomainRepository reservedSubdomainRepository,
            ApiKeyRepository apiKeyRepository,
            AccountQuotaService accountQuotaService
    ) {
        this.reservedSubdomainRepository = reservedSubdomainRepository;
        this.apiKeyRepository = apiKeyRepository;
        this.accountQuotaService = accountQuotaService;
    }

    @Transactional
    public ReservedSubdomainEntity reserve(String rawSubdomain, UUID apiKeyId) {
        if (rawSubdomain == null || rawSubdomain.isBlank()) {
            throw new IllegalArgumentException("Subdomain must not be blank");
        }
        String normalized = rawSubdomain.trim().toLowerCase(Locale.ROOT);
        if (!VALID_SUBDOMAIN.matcher(normalized).matches()) {
            throw new IllegalArgumentException("Invalid subdomain format: " + rawSubdomain);
        }
        if (RESERVED_SYSTEM_SUBDOMAINS.contains(normalized)) {
            throw new IllegalArgumentException("Subdomain '" + normalized + "' is reserved by the system");
        }
        ApiKeyEntity apiKey = apiKeyRepository.findById(apiKeyId)
                .orElseThrow(() -> new IllegalArgumentException("API key not found: " + apiKeyId));

        if (apiKey.getOwnerUserId() != null) {
            AccountQuotaEntity quota = accountQuotaService.getOrCreateQuota(
                    apiKey.getOwnerUserId(), apiKey.getOwnerUsername());
            List<UUID> accountKeyIds = apiKeyRepository
                    .findByOwnerUserIdOrderByCreatedAtDesc(apiKey.getOwnerUserId())
                    .stream()
                    .map(ApiKeyEntity::getId)
                    .toList();
            long currentCount = accountKeyIds.isEmpty()
                    ? 0L
                    : reservedSubdomainRepository.countByApiKeyIdIn(accountKeyIds);
            if (currentCount >= quota.getMaxSubdomains()) {
                throw new IllegalStateException(
                        "Subdomain limit reached (" + currentCount + "/" + quota.getMaxSubdomains()
                                + ") for your account. Release an existing subdomain or request a quota increase.");
            }
        }

        if (reservedSubdomainRepository.findBySubdomain(normalized).isPresent()) {
            throw new IllegalStateException("Subdomain '" + normalized + "' is already reserved");
        }
        return reservedSubdomainRepository.save(
                new ReservedSubdomainEntity(UUID.randomUUID(), normalized, apiKeyId)
        );
    }

    @Transactional(readOnly = true)
    public long countByApiKeyIds(Collection<UUID> apiKeyIds) {
        if (apiKeyIds == null || apiKeyIds.isEmpty()) {
            return 0L;
        }
        return reservedSubdomainRepository.countByApiKeyIdIn(apiKeyIds);
    }

    @Transactional(readOnly = true)
    public void verifyAllowedForApiKey(String subdomain, UUID apiKeyId) {
        Optional<ReservedSubdomainEntity> reserved = reservedSubdomainRepository.findBySubdomain(subdomain);
        if (reserved.isPresent()) {
            UUID ownerId = reserved.get().getApiKeyId();
            if (apiKeyId == null || !ownerId.equals(apiKeyId)) {
                throw new IllegalStateException("Subdomain '" + subdomain + "' is reserved by another account");
            }
        }
    }

    @Transactional(readOnly = true)
    public boolean isReserved(String subdomain) {
        return reservedSubdomainRepository.findBySubdomain(subdomain).isPresent();
    }

    @Transactional(readOnly = true)
    public List<ReservedSubdomainEntity> listAll() {
        return reservedSubdomainRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<ReservedSubdomainEntity> listByApiKeyIds(Collection<UUID> apiKeyIds) {
        if (apiKeyIds == null || apiKeyIds.isEmpty()) {
            return List.of();
        }
        return reservedSubdomainRepository.findByApiKeyIdInOrderByCreatedAtDesc(apiKeyIds);
    }

    @Transactional
    public boolean release(UUID id) {
        if (!reservedSubdomainRepository.existsById(id)) {
            return false;
        }
        reservedSubdomainRepository.deleteById(id);
        return true;
    }

    @Transactional
    public boolean releaseForApiKeys(UUID id, Collection<UUID> allowedApiKeyIds) {
        Optional<ReservedSubdomainEntity> opt = reservedSubdomainRepository.findById(id);
        if (opt.isEmpty() || !allowedApiKeyIds.contains(opt.get().getApiKeyId())) {
            return false;
        }
        reservedSubdomainRepository.deleteById(id);
        return true;
    }
}
