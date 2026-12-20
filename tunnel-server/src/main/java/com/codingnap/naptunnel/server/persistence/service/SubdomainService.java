package com.codingnap.naptunnel.server.persistence.service;

import com.codingnap.naptunnel.server.persistence.entity.ReservedSubdomainEntity;
import com.codingnap.naptunnel.server.persistence.repository.ApiKeyRepository;
import com.codingnap.naptunnel.server.persistence.repository.ReservedSubdomainRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class SubdomainService {

    private static final Pattern VALID_SUBDOMAIN = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");

    private final ReservedSubdomainRepository reservedSubdomainRepository;
    private final ApiKeyRepository apiKeyRepository;

    public SubdomainService(
            ReservedSubdomainRepository reservedSubdomainRepository,
            ApiKeyRepository apiKeyRepository
    ) {
        this.reservedSubdomainRepository = reservedSubdomainRepository;
        this.apiKeyRepository = apiKeyRepository;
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
        if (!apiKeyRepository.existsById(apiKeyId)) {
            throw new IllegalArgumentException("API key not found: " + apiKeyId);
        }
        if (reservedSubdomainRepository.findBySubdomain(normalized).isPresent()) {
            throw new IllegalStateException("Subdomain '" + normalized + "' is already reserved");
        }
        return reservedSubdomainRepository.save(
                new ReservedSubdomainEntity(UUID.randomUUID(), normalized, apiKeyId)
        );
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

    @Transactional
    public boolean release(UUID id) {
        if (!reservedSubdomainRepository.existsById(id)) {
            return false;
        }
        reservedSubdomainRepository.deleteById(id);
        return true;
    }
}
