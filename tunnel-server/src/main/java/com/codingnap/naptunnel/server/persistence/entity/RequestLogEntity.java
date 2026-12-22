package com.codingnap.naptunnel.server.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "request_logs")
public class RequestLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private UUID sessionId;

    @Column(name = "request_id", nullable = false)
    private UUID requestId;

    @Column(nullable = false, length = 10)
    private String method;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String path;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(name = "request_bytes", nullable = false)
    private long requestBytes;

    @Column(name = "response_bytes", nullable = false)
    private long responseBytes;

    @Column(name = "duration_ms", nullable = false)
    private int durationMs;

    @Column(name = "client_ip", length = 45)
    private String clientIp;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected RequestLogEntity() {
    }

    public RequestLogEntity(
            UUID sessionId,
            UUID requestId,
            String method,
            String path,
            Integer statusCode,
            long requestBytes,
            long responseBytes,
            int durationMs,
            String clientIp
    ) {
        this.sessionId = sessionId;
        this.requestId = requestId;
        this.method = method;
        this.path = path;
        this.statusCode = statusCode;
        this.requestBytes = requestBytes;
        this.responseBytes = responseBytes;
        this.durationMs = durationMs;
        this.clientIp = clientIp;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public UUID getSessionId() {
        return sessionId;
    }

    public UUID getRequestId() {
        return requestId;
    }

    public String getMethod() {
        return method;
    }

    public String getPath() {
        return path;
    }

    public Integer getStatusCode() {
        return statusCode;
    }

    public long getRequestBytes() {
        return requestBytes;
    }

    public long getResponseBytes() {
        return responseBytes;
    }

    public int getDurationMs() {
        return durationMs;
    }

    public String getClientIp() {
        return clientIp;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
