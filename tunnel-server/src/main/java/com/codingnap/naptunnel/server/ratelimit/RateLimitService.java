package com.codingnap.naptunnel.server.ratelimit;

import com.codingnap.naptunnel.server.config.TunnelProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * High-level rate-limiting facade covering all 3 NapTunnel ingress surfaces:
 * public tunnel proxy, WebSocket handshakes, and control-plane REST APIs.
 */
@Service
public class RateLimitService {

    private static final Logger log = LoggerFactory.getLogger(RateLimitService.class);

    private final TunnelProperties properties;
    private final RateLimitStore store;

    public RateLimitService(
            TunnelProperties properties,
            InMemoryRateLimitStore inMemoryStore,
            ObjectProvider<StringRedisTemplate> redisTemplateProvider
    ) {
        this.properties = properties;
        TunnelProperties.RateLimit cfg = properties.effectiveRateLimit();
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();

        if ("redis".equalsIgnoreCase(cfg.store()) && redisTemplate != null) {
            this.store = new RedisRateLimitStore(redisTemplate, inMemoryStore, cfg.failOpen());
            log.info("Rate limiter initialized with Redis store (enabled={}, failOpen={})",
                    cfg.enabled(), cfg.failOpen());
        } else {
            this.store = inMemoryStore;
            log.info("Rate limiter initialized with in-memory store (enabled={}, configuredStore={})",
                    cfg.enabled(), cfg.store());
        }
    }

    public RateLimitDecision checkProxyVisitor(String subdomain, String clientIp) {
        TunnelProperties.RateLimit cfg = properties.effectiveRateLimit();
        if (!cfg.enabled()) {
            return RateLimitDecision.unlimited();
        }
        RateLimitRule rule = new RateLimitRule(cfg.proxyIpRpm(), cfg.proxyIpBurst());
        return store.tryConsume("rl:proxy:ip:" + subdomain + ":" + sanitizeKeyPart(clientIp), rule);
    }

    public RateLimitDecision checkProxyTunnel(UUID apiKeyId, String subdomain, Integer keyRpmOverride) {
        TunnelProperties.RateLimit cfg = properties.effectiveRateLimit();
        if (!cfg.enabled()) {
            return RateLimitDecision.unlimited();
        }
        int rpm = (keyRpmOverride != null && keyRpmOverride > 0) ? keyRpmOverride : cfg.proxyKeyRpm();
        int burst = (keyRpmOverride != null && keyRpmOverride > 0)
                ? Math.max(1, Math.min(keyRpmOverride, Math.max(5, keyRpmOverride / 5)))
                : cfg.proxyKeyBurst();
        RateLimitRule rule = new RateLimitRule(rpm, burst);

        String bucketKey = (apiKeyId != null)
                ? "rl:proxy:key:" + apiKeyId
                : "rl:proxy:sub:" + subdomain;
        return store.tryConsume(bucketKey, rule);
    }

    public RateLimitDecision checkWebSocketHandshake(String clientIp) {
        TunnelProperties.RateLimit cfg = properties.effectiveRateLimit();
        if (!cfg.enabled()) {
            return RateLimitDecision.unlimited();
        }
        RateLimitRule rule = new RateLimitRule(cfg.wsHandshakeRpm(), cfg.wsHandshakeBurst());
        return store.tryConsume("rl:ws:ip:" + sanitizeKeyPart(clientIp), rule);
    }

    public RateLimitDecision checkUserApi(String clientIp) {
        TunnelProperties.RateLimit cfg = properties.effectiveRateLimit();
        if (!cfg.enabled()) {
            return RateLimitDecision.unlimited();
        }
        RateLimitRule rule = new RateLimitRule(cfg.userApiRpm(), cfg.userApiBurst());
        return store.tryConsume("rl:api:ip:" + sanitizeKeyPart(clientIp), rule);
    }

    public RateLimitDecision checkAdminApi(String clientIp) {
        TunnelProperties.RateLimit cfg = properties.effectiveRateLimit();
        if (!cfg.enabled()) {
            return RateLimitDecision.unlimited();
        }
        RateLimitRule rule = new RateLimitRule(cfg.adminApiRpm(), cfg.adminApiBurst());
        return store.tryConsume("rl:admin:ip:" + sanitizeKeyPart(clientIp), rule);
    }

    private static String sanitizeKeyPart(String raw) {
        if (raw == null || raw.isBlank()) {
            return "unknown";
        }
        return raw.trim().replace(' ', '_');
    }
}
