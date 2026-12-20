package com.codingnap.naptunnel.server.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tunnel_sessions")
public class TunnelSessionEntity {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_CLOSED = "CLOSED";
    public static final String STATUS_EXPIRED = "EXPIRED";

    @Id
    private UUID id;

    @Column(name = "api_key_id")
    private UUID apiKeyId;

    @Column(nullable = false, length = 63)
    private String subdomain;

    @Column(name = "local_port", nullable = false)
    private int localPort;

    @Column(name = "client_ip", length = 45)
    private String clientIp;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "connected_at", nullable = false)
    private Instant connectedAt;

    @Column(name = "disconnected_at")
    private Instant disconnectedAt;

    protected TunnelSessionEntity() {
    }

    public TunnelSessionEntity(UUID id, UUID apiKeyId, String subdomain, int localPort, String clientIp) {
        this.id = id;
        this.apiKeyId = apiKeyId;
        this.subdomain = subdomain;
        this.localPort = localPort;
        this.clientIp = clientIp;
        this.status = STATUS_ACTIVE;
        this.connectedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getApiKeyId() {
        return apiKeyId;
    }

    public String getSubdomain() {
        return subdomain;
    }

    public int getLocalPort() {
        return localPort;
    }

    public String getClientIp() {
        return clientIp;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getConnectedAt() {
        return connectedAt;
    }

    public Instant getDisconnectedAt() {
        return disconnectedAt;
    }

    public void setDisconnectedAt(Instant disconnectedAt) {
        this.disconnectedAt = disconnectedAt;
    }
}
