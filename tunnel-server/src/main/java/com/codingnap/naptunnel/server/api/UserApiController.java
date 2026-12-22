package com.codingnap.naptunnel.server.api;

import com.codingnap.naptunnel.server.config.TunnelProperties;
import com.codingnap.naptunnel.server.persistence.entity.AccountQuotaEntity;
import com.codingnap.naptunnel.server.persistence.entity.ApiKeyEntity;
import com.codingnap.naptunnel.server.persistence.entity.RequestLogEntity;
import com.codingnap.naptunnel.server.persistence.entity.ReservedSubdomainEntity;
import com.codingnap.naptunnel.server.persistence.entity.TunnelSessionEntity;
import com.codingnap.naptunnel.server.persistence.service.AccountQuotaService;
import com.codingnap.naptunnel.server.persistence.service.ApiKeyService;
import com.codingnap.naptunnel.server.persistence.service.SessionAuditService;
import com.codingnap.naptunnel.server.persistence.service.SubdomainService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Self-service user API protected by CodingNap HS256 JWT access tokens.
 */
@RestController
@RequestMapping("/_tunnel/api")
public class UserApiController {

    private final JwtTokenVerifier jwtVerifier;
    private final ApiKeyService apiKeyService;
    private final SubdomainService subdomainService;
    private final SessionAuditService sessionAuditService;
    private final AccountQuotaService accountQuotaService;
    private final TunnelProperties properties;

    public UserApiController(
            JwtTokenVerifier jwtVerifier,
            ApiKeyService apiKeyService,
            SubdomainService subdomainService,
            SessionAuditService sessionAuditService,
            AccountQuotaService accountQuotaService,
            TunnelProperties properties
    ) {
        this.jwtVerifier = jwtVerifier;
        this.apiKeyService = apiKeyService;
        this.subdomainService = subdomainService;
        this.sessionAuditService = sessionAuditService;
        this.accountQuotaService = accountQuotaService;
        this.properties = properties;
    }

    public record CreateKeyRequest(String name) {
    }

    public record CreatedKeyResponse(
            UUID id, String name, String keyPrefix, String apiKey, int maxTunnels, Instant createdAt
    ) {
    }

    public record ApiKeySummary(
            UUID id, String name, String keyPrefix, int maxTunnels, int rateLimitRpm, boolean active, Instant createdAt, Instant lastUsedAt
    ) {
    }

    public record ReserveSubdomainRequest(String subdomain, UUID apiKeyId) {
    }

    public record SubdomainResponse(
            UUID id, String subdomain, String publicUrl, UUID apiKeyId, Instant createdAt
    ) {
    }

    public record SessionResponse(
            UUID id, UUID apiKeyId, String subdomain, String publicUrl, int localPort,
            String clientIp, String status, Instant connectedAt, Instant disconnectedAt
    ) {
    }

    public record PaginatedLogsResponse(
            List<RequestLogEntity> items,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean hasNext,
            boolean hasPrevious
    ) {
        public static PaginatedLogsResponse from(Page<RequestLogEntity> page) {
            return new PaginatedLogsResponse(
                    page.getContent(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages(),
                    page.hasNext(),
                    page.hasPrevious()
            );
        }
    }

    @GetMapping("/me")
    public Map<String, Object> me(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader
    ) {
        JwtTokenVerifier.AuthenticatedUser user = jwtVerifier.verifyBearerHeader(authHeader);
        AccountQuotaEntity quota = accountQuotaService.getOrCreateQuota(user.userId(), user.username());
        List<UUID> keyIds = apiKeyService.listKeyIdsByOwner(user.userId());
        long usedSubdomains = subdomainService.countByApiKeyIds(keyIds);
        TunnelProperties.RateLimit rl = properties.effectiveRateLimit();

        return Map.ofEntries(
                Map.entry("userId", user.userId()),
                Map.entry("username", user.username()),
                Map.entry("name", user.name()),
                Map.entry("baseDomain", properties.baseDomain()),
                Map.entry("maxSubdomains", quota.getMaxSubdomains()),
                Map.entry("usedSubdomains", usedSubdomains),
                Map.entry("defaultMaxTunnelsPerKey", 3),
                Map.entry("defaultRateLimitRpm", rl.proxyKeyRpm()),
                Map.entry("visitorRateLimitRpm", rl.proxyIpRpm()),
                Map.entry("maxBodyBytes", properties.maxBodyBytes()),
                Map.entry("logRetentionDays", properties.effectiveLogRetentionDays())
        );
    }

    @GetMapping("/keys")
    public List<ApiKeySummary> listKeys(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader
    ) {
        JwtTokenVerifier.AuthenticatedUser user = jwtVerifier.verifyBearerHeader(authHeader);
        int defaultRpm = properties.effectiveRateLimit().proxyKeyRpm();
        return apiKeyService.listByOwner(user.userId()).stream()
                .map(e -> new ApiKeySummary(
                        e.getId(), e.getName(), e.getKeyPrefix(), e.getMaxTunnels(),
                        e.getRateLimitRpm() != null ? e.getRateLimitRpm() : defaultRpm,
                        e.isActive(), e.getCreatedAt(), e.getLastUsedAt()))
                .toList();
    }

    @PostMapping("/keys")
    public ResponseEntity<CreatedKeyResponse> createKey(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            @RequestBody CreateKeyRequest request
    ) {
        JwtTokenVerifier.AuthenticatedUser user = jwtVerifier.verifyBearerHeader(authHeader);
        try {
            ApiKeyService.CreatedApiKey created = apiKeyService.createKeyForUser(
                    request.name(), 3, user.userId(), user.username());
            ApiKeyEntity e = created.entity();
            return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedKeyResponse(
                    e.getId(), e.getName(), e.getKeyPrefix(), created.plaintextToken(), e.getMaxTunnels(), e.getCreatedAt()
            ));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @DeleteMapping("/keys/{id}")
    public Map<String, Object> revokeKey(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            @PathVariable UUID id
    ) {
        JwtTokenVerifier.AuthenticatedUser user = jwtVerifier.verifyBearerHeader(authHeader);
        if (!apiKeyService.revokeKeyForOwner(id, user.userId())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "API key not found");
        }
        return Map.of("revoked", true, "id", id);
    }

    @GetMapping("/subdomains")
    public List<SubdomainResponse> listSubdomains(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader
    ) {
        JwtTokenVerifier.AuthenticatedUser user = jwtVerifier.verifyBearerHeader(authHeader);
        List<UUID> keyIds = apiKeyService.listKeyIdsByOwner(user.userId());
        return subdomainService.listByApiKeyIds(keyIds).stream()
                .map(s -> new SubdomainResponse(
                        s.getId(), s.getSubdomain(), properties.formatPublicUrl(s.getSubdomain()),
                        s.getApiKeyId(), s.getCreatedAt()))
                .toList();
    }

    @PostMapping("/subdomains")
    public ResponseEntity<SubdomainResponse> reserveSubdomain(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            @RequestBody ReserveSubdomainRequest request
    ) {
        JwtTokenVerifier.AuthenticatedUser user = jwtVerifier.verifyBearerHeader(authHeader);
        if (request.apiKeyId() == null || !apiKeyService.isOwnedBy(request.apiKeyId(), user.userId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Selected API key does not belong to your account");
        }
        try {
            ReservedSubdomainEntity saved = subdomainService.reserve(request.subdomain(), request.apiKeyId());
            return ResponseEntity.status(HttpStatus.CREATED).body(new SubdomainResponse(
                    saved.getId(), saved.getSubdomain(), properties.formatPublicUrl(saved.getSubdomain()),
                    saved.getApiKeyId(), saved.getCreatedAt()
            ));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    @DeleteMapping("/subdomains/{id}")
    public Map<String, Object> releaseSubdomain(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            @PathVariable UUID id
    ) {
        JwtTokenVerifier.AuthenticatedUser user = jwtVerifier.verifyBearerHeader(authHeader);
        List<UUID> keyIds = apiKeyService.listKeyIdsByOwner(user.userId());
        if (!subdomainService.releaseForApiKeys(id, keyIds)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserved subdomain not found");
        }
        return Map.of("released", true, "id", id);
    }

    @GetMapping("/sessions")
    public List<SessionResponse> listSessions(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader
    ) {
        JwtTokenVerifier.AuthenticatedUser user = jwtVerifier.verifyBearerHeader(authHeader);
        List<UUID> keyIds = apiKeyService.listKeyIdsByOwner(user.userId());
        return sessionAuditService.listRecentSessionsForApiKeys(keyIds).stream()
                .map(s -> new SessionResponse(
                        s.getId(), s.getApiKeyId(), s.getSubdomain(), properties.formatPublicUrl(s.getSubdomain()),
                        s.getLocalPort(), s.getClientIp(), s.getStatus(), s.getConnectedAt(), s.getDisconnectedAt()))
                .toList();
    }

    @GetMapping("/sessions/{sessionId}/logs")
    public PaginatedLogsResponse listSessionLogs(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authHeader,
            @PathVariable UUID sessionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        JwtTokenVerifier.AuthenticatedUser user = jwtVerifier.verifyBearerHeader(authHeader);
        List<UUID> keyIds = apiKeyService.listKeyIdsByOwner(user.userId());
        return sessionAuditService.listLogsForOwnedSession(sessionId, keyIds, page, size)
                .map(PaginatedLogsResponse::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Tunnel session not found"));
    }
}
