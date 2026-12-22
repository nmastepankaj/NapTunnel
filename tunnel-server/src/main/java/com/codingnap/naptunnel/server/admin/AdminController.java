package com.codingnap.naptunnel.server.admin;

import com.codingnap.naptunnel.server.api.UserApiController;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/_tunnel/admin")
public class AdminController {

    private static final String ADMIN_KEY_HEADER = "X-Admin-Key";

    private final TunnelProperties properties;
    private final ApiKeyService apiKeyService;
    private final SubdomainService subdomainService;
    private final SessionAuditService sessionAuditService;
    private final AccountQuotaService accountQuotaService;

    public AdminController(
            TunnelProperties properties,
            ApiKeyService apiKeyService,
            SubdomainService subdomainService,
            SessionAuditService sessionAuditService,
            AccountQuotaService accountQuotaService
    ) {
        this.properties = properties;
        this.apiKeyService = apiKeyService;
        this.subdomainService = subdomainService;
        this.sessionAuditService = sessionAuditService;
        this.accountQuotaService = accountQuotaService;
    }

    public record CreateKeyRequest(String name, Integer maxTunnels, Integer rateLimitRpm) {
    }

    public record UpdateRateLimitRequest(Integer rateLimitRpm) {
    }

    public record CreatedKeyResponse(
            UUID id, String name, String keyPrefix, String apiKey, int maxTunnels, Integer rateLimitRpm, Instant createdAt
    ) {
    }

    public record ApiKeySummary(
            UUID id, String name, String keyPrefix, int maxTunnels, Integer rateLimitRpm, boolean active, Instant createdAt, Instant lastUsedAt
    ) {
    }

    public record ReserveSubdomainRequest(String subdomain, UUID apiKeyId) {
    }

    public record UpdateAccountQuotaRequest(Integer maxSubdomains, String username) {
    }

    @PostMapping("/keys")
    public ResponseEntity<CreatedKeyResponse> createKey(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey,
            @RequestBody CreateKeyRequest request
    ) {
        requireAdmin(adminKey);
        try {
            ApiKeyService.CreatedApiKey created = apiKeyService.createKey(
                    request.name(), request.maxTunnels(), request.rateLimitRpm());
            ApiKeyEntity e = created.entity();
            return ResponseEntity.status(HttpStatus.CREATED).body(new CreatedKeyResponse(
                    e.getId(), e.getName(), e.getKeyPrefix(), created.plaintextToken(),
                    e.getMaxTunnels(), e.getRateLimitRpm(), e.getCreatedAt()
            ));
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @GetMapping("/keys")
    public List<ApiKeySummary> listKeys(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey
    ) {
        requireAdmin(adminKey);
        return apiKeyService.listAll().stream()
                .map(e -> new ApiKeySummary(
                        e.getId(), e.getName(), e.getKeyPrefix(), e.getMaxTunnels(), e.getRateLimitRpm(),
                        e.isActive(), e.getCreatedAt(), e.getLastUsedAt()))
                .toList();
    }

    @PatchMapping("/keys/{id}/rate-limit")
    public ApiKeySummary updateKeyRateLimit(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey,
            @PathVariable UUID id,
            @RequestBody UpdateRateLimitRequest request
    ) {
        requireAdmin(adminKey);
        try {
            ApiKeyEntity e = apiKeyService.updateRateLimit(id, request.rateLimitRpm())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "API key not found"));
            return new ApiKeySummary(
                    e.getId(), e.getName(), e.getKeyPrefix(), e.getMaxTunnels(), e.getRateLimitRpm(),
                    e.isActive(), e.getCreatedAt(), e.getLastUsedAt());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    @DeleteMapping("/keys/{id}")
    public Map<String, Object> revokeKey(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey,
            @PathVariable UUID id
    ) {
        requireAdmin(adminKey);
        if (!apiKeyService.revokeKey(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "API key not found");
        }
        return Map.of("revoked", true, "id", id);
    }

    @PostMapping("/subdomains")
    public ResponseEntity<ReservedSubdomainEntity> reserveSubdomain(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey,
            @RequestBody ReserveSubdomainRequest request
    ) {
        requireAdmin(adminKey);
        try {
            ReservedSubdomainEntity saved = subdomainService.reserve(request.subdomain(), request.apiKeyId());
            return ResponseEntity.status(HttpStatus.CREATED).body(saved);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
    }

    @GetMapping("/subdomains")
    public List<ReservedSubdomainEntity> listSubdomains(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey
    ) {
        requireAdmin(adminKey);
        return subdomainService.listAll();
    }

    @DeleteMapping("/subdomains/{id}")
    public Map<String, Object> releaseSubdomain(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey,
            @PathVariable UUID id
    ) {
        requireAdmin(adminKey);
        if (!subdomainService.release(id)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserved subdomain not found");
        }
        return Map.of("released", true, "id", id);
    }

    @GetMapping("/sessions")
    public List<TunnelSessionEntity> listSessions(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey
    ) {
        requireAdmin(adminKey);
        return sessionAuditService.listRecentSessions();
    }

    @GetMapping("/sessions/{sessionId}/logs")
    public UserApiController.PaginatedLogsResponse listSessionLogs(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey,
            @PathVariable UUID sessionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        requireAdmin(adminKey);
        return UserApiController.PaginatedLogsResponse.from(
                sessionAuditService.listLogsForSession(sessionId, page, size));
    }

    @GetMapping("/accounts/quotas")
    public List<AccountQuotaEntity> listAccountQuotas(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey
    ) {
        requireAdmin(adminKey);
        return accountQuotaService.listAll();
    }

    @PutMapping("/accounts/{userId}/quota")
    public AccountQuotaEntity updateAccountQuota(
            @RequestHeader(value = ADMIN_KEY_HEADER, required = false) String adminKey,
            @PathVariable Long userId,
            @RequestBody UpdateAccountQuotaRequest request
    ) {
        requireAdmin(adminKey);
        if (request == null || request.maxSubdomains() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "maxSubdomains is required");
        }
        try {
            return accountQuotaService.updateMaxSubdomains(userId, request.username(), request.maxSubdomains());
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    private void requireAdmin(String providedKey) {
        String configured = properties.adminKey();
        if (configured == null || configured.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Admin API is not configured");
        }
        if (providedKey == null || !MessageDigest.isEqual(
                configured.getBytes(StandardCharsets.UTF_8),
                providedKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid X-Admin-Key");
        }
    }
}
