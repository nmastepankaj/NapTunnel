package com.codingnap.naptunnel.server.persistence.service;

import com.codingnap.naptunnel.server.config.TunnelProperties;
import com.codingnap.naptunnel.server.persistence.entity.AccountQuotaEntity;
import com.codingnap.naptunnel.server.persistence.repository.AccountQuotaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AccountQuotaService {

    private final AccountQuotaRepository accountQuotaRepository;
    private final TunnelProperties properties;

    public AccountQuotaService(
            AccountQuotaRepository accountQuotaRepository,
            TunnelProperties properties
    ) {
        this.accountQuotaRepository = accountQuotaRepository;
        this.properties = properties;
    }

    @Transactional
    public AccountQuotaEntity getOrCreateQuota(Long ownerUserId, String ownerUsername) {
        return accountQuotaRepository.findById(ownerUserId)
                .map(existing -> {
                    if (ownerUsername != null && !ownerUsername.isBlank()
                            && !ownerUsername.equals(existing.getOwnerUsername())) {
                        existing.setOwnerUsername(ownerUsername);
                        return accountQuotaRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> accountQuotaRepository.save(
                        new AccountQuotaEntity(ownerUserId, ownerUsername, properties.effectiveDefaultMaxSubdomains())
                ));
    }

    @Transactional(readOnly = true)
    public int getMaxSubdomains(Long ownerUserId) {
        if (ownerUserId == null) {
            return properties.effectiveDefaultMaxSubdomains();
        }
        return accountQuotaRepository.findById(ownerUserId)
                .map(AccountQuotaEntity::getMaxSubdomains)
                .orElse(properties.effectiveDefaultMaxSubdomains());
    }

    @Transactional
    public AccountQuotaEntity updateMaxSubdomains(Long ownerUserId, String ownerUsername, int maxSubdomains) {
        if (ownerUserId == null) {
            throw new IllegalArgumentException("ownerUserId must not be null");
        }
        if (maxSubdomains <= 0 || maxSubdomains > 1000) {
            throw new IllegalArgumentException("maxSubdomains must be between 1 and 1000");
        }
        AccountQuotaEntity entity = accountQuotaRepository.findById(ownerUserId)
                .orElseGet(() -> new AccountQuotaEntity(ownerUserId, ownerUsername, maxSubdomains));
        entity.setMaxSubdomains(maxSubdomains);
        if (ownerUsername != null && !ownerUsername.isBlank()) {
            entity.setOwnerUsername(ownerUsername);
        }
        return accountQuotaRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public List<AccountQuotaEntity> listAll() {
        return accountQuotaRepository.findAll();
    }
}
