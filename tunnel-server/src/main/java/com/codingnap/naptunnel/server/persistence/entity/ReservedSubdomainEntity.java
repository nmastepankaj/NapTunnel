package com.codingnap.naptunnel.server.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reserved_subdomains")
public class ReservedSubdomainEntity {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 63)
    private String subdomain;

    @Column(name = "api_key_id", nullable = false)
    private UUID apiKeyId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReservedSubdomainEntity() {
    }

    public ReservedSubdomainEntity(UUID id, String subdomain, UUID apiKeyId) {
        this.id = id;
        this.subdomain = subdomain;
        this.apiKeyId = apiKeyId;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getSubdomain() {
        return subdomain;
    }

    public UUID getApiKeyId() {
        return apiKeyId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
