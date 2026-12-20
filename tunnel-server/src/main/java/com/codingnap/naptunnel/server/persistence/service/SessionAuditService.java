package com.codingnap.naptunnel.server.persistence.service;

import com.codingnap.naptunnel.server.persistence.entity.RequestLogEntity;
import com.codingnap.naptunnel.server.persistence.entity.TunnelSessionEntity;
import com.codingnap.naptunnel.server.persistence.repository.RequestLogRepository;
import com.codingnap.naptunnel.server.persistence.repository.TunnelSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class SessionAuditService {

    private static final Logger log = LoggerFactory.getLogger(SessionAuditService.class);

    private final TunnelSessionRepository sessionRepository;
    private final RequestLogRepository requestLogRepository;

    public SessionAuditService(
            TunnelSessionRepository sessionRepository,
            RequestLogRepository requestLogRepository
    ) {
        this.sessionRepository = sessionRepository;
        this.requestLogRepository = requestLogRepository;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void cleanupOrphanedSessionsOnStartup() {
        int cleaned = sessionRepository.markAllWithStatusAs(
                TunnelSessionEntity.STATUS_ACTIVE,
                TunnelSessionEntity.STATUS_EXPIRED,
                Instant.now()
        );
        if (cleaned > 0) {
            log.info("Marked {} orphaned ACTIVE tunnel session(s) as EXPIRED on startup", cleaned);
        }
    }

    @Transactional
    public void recordSessionOpened(UUID sessionId, UUID apiKeyId, String subdomain, int localPort, String clientIp) {
        TunnelSessionEntity entity = new TunnelSessionEntity(sessionId, apiKeyId, subdomain, localPort, clientIp);
        sessionRepository.save(entity);
    }

    @Transactional
    public void recordSessionClosed(UUID sessionId) {
        sessionRepository.findById(sessionId).ifPresent(entity -> {
            entity.setStatus(TunnelSessionEntity.STATUS_CLOSED);
            entity.setDisconnectedAt(Instant.now());
            sessionRepository.save(entity);
        });
    }

    @Async("auditExecutor")
    @Transactional
    public void logRequestAsync(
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
        try {
            RequestLogEntity entry = new RequestLogEntity(
                    sessionId, requestId, method, path, statusCode,
                    requestBytes, responseBytes, durationMs, clientIp
            );
            requestLogRepository.save(entry);
        } catch (Exception e) {
            log.warn("Failed to persist request log for session={} requestId={}: {}",
                    sessionId, requestId, e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<TunnelSessionEntity> listRecentSessions() {
        return sessionRepository.findTop50ByOrderByConnectedAtDesc();
    }

    @Transactional(readOnly = true)
    public List<TunnelSessionEntity> listRecentSessionsForApiKeys(Collection<UUID> apiKeyIds) {
        if (apiKeyIds == null || apiKeyIds.isEmpty()) {
            return List.of();
        }
        return sessionRepository.findTop50ByApiKeyIdInOrderByConnectedAtDesc(apiKeyIds);
    }

    @Transactional(readOnly = true)
    public Optional<List<RequestLogEntity>> listLogsForOwnedSession(UUID sessionId, Collection<UUID> apiKeyIds) {
        if (apiKeyIds == null || apiKeyIds.isEmpty()) {
            return Optional.empty();
        }
        if (sessionRepository.findByIdAndApiKeyIdIn(sessionId, apiKeyIds).isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(requestLogRepository.findTop100BySessionIdOrderByCreatedAtDesc(sessionId));
    }

    @Transactional(readOnly = true)
    public List<RequestLogEntity> listLogsForSession(UUID sessionId) {
        return requestLogRepository.findTop100BySessionIdOrderByCreatedAtDesc(sessionId);
    }
}
