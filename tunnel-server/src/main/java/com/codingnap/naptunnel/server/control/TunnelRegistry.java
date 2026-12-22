package com.codingnap.naptunnel.server.control;

import com.codingnap.naptunnel.server.persistence.service.SessionAuditService;
import com.codingnap.naptunnel.server.persistence.service.SubdomainService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Component
public class TunnelRegistry {

    private static final Logger log = LoggerFactory.getLogger(TunnelRegistry.class);
    private static final String ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    private static final int RANDOM_SUBDOMAIN_LENGTH = 6;
    private static final Pattern VALID_SUBDOMAIN = Pattern.compile("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$");
    private static final Set<String> RESERVED_SYSTEM_SUBDOMAINS = Set.of(
            "www", "api", "admin", "tunnel", "naptunnel", "mail", "smtp", "ftp", "status", "docs"
    );

    private final SecureRandom random = new SecureRandom();
    private final ConcurrentHashMap<String, TunnelSession> bySubdomain = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, TunnelSession> byWsId = new ConcurrentHashMap<>();

    private final SubdomainService subdomainService;
    private final SessionAuditService sessionAuditService;

    public TunnelRegistry(SubdomainService subdomainService, SessionAuditService sessionAuditService) {
        this.subdomainService = subdomainService;
        this.sessionAuditService = sessionAuditService;
    }

    public TunnelSession register(
            WebSocketSession wsSession,
            UUID apiKeyId,
            Integer maxTunnels,
            Integer rateLimitRpm,
            String clientIp,
            String requestedSubdomain,
            int localPort
    ) {
        if (apiKeyId != null && maxTunnels != null && maxTunnels > 0) {
            long currentActive = bySubdomain.values().stream()
                    .filter(s -> apiKeyId.equals(s.apiKeyId()))
                    .count();
            if (currentActive >= maxTunnels) {
                throw new IllegalStateException("Active tunnel limit (" + maxTunnels + ") reached for this API key");
            }
        }

        String subdomain = resolveSubdomain(requestedSubdomain, apiKeyId);
        UUID sessionId = UUID.randomUUID();
        TunnelSession tunnel = new TunnelSession(sessionId, apiKeyId, rateLimitRpm, subdomain, localPort, wsSession);

        TunnelSession existing = bySubdomain.putIfAbsent(subdomain, tunnel);
        if (existing != null) {
            throw new IllegalStateException("Subdomain '" + subdomain + "' is already in use");
        }
        byWsId.put(wsSession.getId(), tunnel);

        sessionAuditService.recordSessionOpened(sessionId, apiKeyId, subdomain, localPort, clientIp);
        log.info("Registered tunnel subdomain='{}' sessionId={} localPort={}", subdomain, sessionId, localPort);
        return tunnel;
    }

    public Optional<TunnelSession> findBySubdomain(String subdomain) {
        if (subdomain == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(bySubdomain.get(subdomain.toLowerCase(Locale.ROOT)));
    }

    public Optional<TunnelSession> findByWsId(String wsId) {
        return Optional.ofNullable(byWsId.get(wsId));
    }

    public void unregisterByWsId(String wsId, String reason) {
        TunnelSession removed = byWsId.remove(wsId);
        if (removed != null) {
            bySubdomain.remove(removed.subdomain(), removed);
            removed.failAllPending(502, reason);
            sessionAuditService.recordSessionClosed(removed.sessionId());
            log.info("Unregistered tunnel subdomain='{}' sessionId={} reason={}",
                    removed.subdomain(), removed.sessionId(), reason);
        }
    }

    public int activeCount() {
        return bySubdomain.size();
    }

    @Scheduled(fixedDelayString = "${naptunnel.heartbeat-interval-ms:20000}")
    public void sendHeartbeats() {
        for (TunnelSession session : bySubdomain.values()) {
            try {
                if (session.isOpen()) {
                    session.sendPing();
                } else {
                    unregisterByWsId(session.wsSession().getId(), "WebSocket session closed");
                }
            } catch (Exception e) {
                log.warn("Heartbeat ping failed for subdomain='{}': {}", session.subdomain(), e.getMessage());
                unregisterByWsId(session.wsSession().getId(), "Heartbeat failed");
            }
        }
    }

    private String resolveSubdomain(String requestedSubdomain, UUID apiKeyId) {
        if (requestedSubdomain != null && !requestedSubdomain.isBlank()) {
            String normalized = requestedSubdomain.trim().toLowerCase(Locale.ROOT);
            if (!VALID_SUBDOMAIN.matcher(normalized).matches()) {
                throw new IllegalArgumentException(
                        "Invalid subdomain '" + requestedSubdomain + "'. Use lowercase letters, digits, and hyphens.");
            }
            if (RESERVED_SYSTEM_SUBDOMAINS.contains(normalized)) {
                throw new IllegalArgumentException("Subdomain '" + normalized + "' is reserved");
            }
            subdomainService.verifyAllowedForApiKey(normalized, apiKeyId);
            if (bySubdomain.containsKey(normalized)) {
                throw new IllegalStateException("Subdomain '" + normalized + "' is already in use");
            }
            return normalized;
        }

        for (int attempt = 0; attempt < 25; attempt++) {
            String candidate = randomSubdomain();
            if (!RESERVED_SYSTEM_SUBDOMAINS.contains(candidate)
                    && !bySubdomain.containsKey(candidate)
                    && !subdomainService.isReserved(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to allocate a unique random subdomain");
    }

    private String randomSubdomain() {
        StringBuilder sb = new StringBuilder(RANDOM_SUBDOMAIN_LENGTH);
        for (int i = 0; i < RANDOM_SUBDOMAIN_LENGTH; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
