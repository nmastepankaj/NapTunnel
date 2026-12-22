package com.codingnap.naptunnel.server.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "api_keys")
public class ApiKeyEntity {

    @Id
    private UUID id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "key_prefix", nullable = false, length = 16)
    private String keyPrefix;

    @Column(name = "key_hash", nullable = false, unique = true, length = 64)
    private String keyHash;

    @Column(name = "max_tunnels", nullable = false)
    private int maxTunnels = 3;

    @Column(name = "rate_limit_rpm")
    private Integer rateLimitRpm;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "owner_user_id")
    private Long ownerUserId;

    @Column(name = "owner_username", length = 150)
    private String ownerUsername;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_used_at")
    private Instant lastUsedAt;

    protected ApiKeyEntity() {
    }

    public ApiKeyEntity(UUID id, String name, String keyPrefix, String keyHash, int maxTunnels) {
        this(id, name, keyPrefix, keyHash, maxTunnels, null, null);
    }

    public ApiKeyEntity(
            UUID id,
            String name,
            String keyPrefix,
            String keyHash,
            int maxTunnels,
            Long ownerUserId,
            String ownerUsername
    ) {
        this.id = id;
        this.name = name;
        this.keyPrefix = keyPrefix;
        this.keyHash = keyHash;
        this.maxTunnels = maxTunnels;
        this.ownerUserId = ownerUserId;
        this.ownerUsername = ownerUsername;
        this.active = true;
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public String getKeyHash() {
        return keyHash;
    }

    public int getMaxTunnels() {
        return maxTunnels;
    }

    public Integer getRateLimitRpm() {
        return rateLimitRpm;
    }

    public void setRateLimitRpm(Integer rateLimitRpm) {
        this.rateLimitRpm = rateLimitRpm;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Long getOwnerUserId() {
        return ownerUserId;
    }

    public String getOwnerUsername() {
        return ownerUsername;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public void setLastUsedAt(Instant lastUsedAt) {
        this.lastUsedAt = lastUsedAt;
    }
}
