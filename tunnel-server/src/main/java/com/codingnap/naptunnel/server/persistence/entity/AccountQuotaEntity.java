package com.codingnap.naptunnel.server.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "account_quotas")
public class AccountQuotaEntity {

    @Id
    @Column(name = "owner_user_id", nullable = false)
    private Long ownerUserId;

    @Column(name = "owner_username", length = 150)
    private String ownerUsername;

    @Column(name = "max_subdomains", nullable = false)
    private int maxSubdomains = 10;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AccountQuotaEntity() {
    }

    public AccountQuotaEntity(Long ownerUserId, String ownerUsername, int maxSubdomains) {
        this.ownerUserId = ownerUserId;
        this.ownerUsername = ownerUsername;
        this.maxSubdomains = maxSubdomains;
        this.updatedAt = Instant.now();
    }

    public Long getOwnerUserId() {
        return ownerUserId;
    }

    public String getOwnerUsername() {
        return ownerUsername;
    }

    public void setOwnerUsername(String ownerUsername) {
        this.ownerUsername = ownerUsername;
    }

    public int getMaxSubdomains() {
        return maxSubdomains;
    }

    public void setMaxSubdomains(int maxSubdomains) {
        this.maxSubdomains = maxSubdomains;
        this.updatedAt = Instant.now();
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
