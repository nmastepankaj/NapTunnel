package com.codingnap.naptunnel.server.ratelimit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.scripting.support.ResourceScriptSource;

import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Distributed Redis-backed token bucket store executing an atomic Lua script
 * ({@code classpath:redis/token_bucket.lua}).
 *
 * <p>If Redis is temporarily unreachable, falls back to {@link InMemoryRateLimitStore}
 * when {@code failOpen=true}, or rejects with HTTP 429 when {@code failOpen=false}.
 */
public class RedisRateLimitStore implements RateLimitStore {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimitStore.class);
    private static final long WARN_INTERVAL_MS = 30_000L;

    private final StringRedisTemplate redisTemplate;
    private final InMemoryRateLimitStore fallbackStore;
    private final boolean failOpen;
    private final DefaultRedisScript<List> tokenBucketScript;
    private final AtomicLong lastWarnMs = new AtomicLong(0L);

    @SuppressWarnings("rawtypes")
    public RedisRateLimitStore(
            StringRedisTemplate redisTemplate,
            InMemoryRateLimitStore fallbackStore,
            boolean failOpen
    ) {
        this.redisTemplate = redisTemplate;
        this.fallbackStore = fallbackStore;
        this.failOpen = failOpen;

        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setScriptSource(new ResourceScriptSource(new ClassPathResource("redis/token_bucket.lua")));
        script.setResultType(List.class);
        this.tokenBucketScript = script;
    }

    @Override
    public RateLimitDecision tryConsume(String key, RateLimitRule rule) {
        try {
            List<?> result = redisTemplate.execute(
                    tokenBucketScript,
                    Collections.singletonList(key),
                    String.valueOf(rule.burst()),
                    String.valueOf(rule.refillPerSecond()),
                    "1"
            );

            if (result == null || result.size() < 4) {
                return handleFailure(key, rule, new IllegalStateException("Unexpected Redis Lua script result: " + result));
            }

            boolean allowed = toLong(result.get(0)) == 1L;
            int remaining = (int) Math.max(0L, toLong(result.get(1)));
            long resetEpoch = toLong(result.get(2));
            long retryAfter = toLong(result.get(3));

            return new RateLimitDecision(allowed, rule.requestsPerMinute(), remaining, resetEpoch, retryAfter);
        } catch (RuntimeException e) {
            return handleFailure(key, rule, e);
        }
    }

    private RateLimitDecision handleFailure(String key, RateLimitRule rule, Exception e) {
        long now = System.currentTimeMillis();
        long prev = lastWarnMs.get();
        if (now - prev >= WARN_INTERVAL_MS && lastWarnMs.compareAndSet(prev, now)) {
            log.warn("Redis rate-limit store error (failOpen={}): {}", failOpen, e.getMessage());
        }

        if (failOpen) {
            return fallbackStore.tryConsume(key, rule);
        }
        long reset = Instant.now().getEpochSecond() + 5L;
        return new RateLimitDecision(false, rule.requestsPerMinute(), 0, reset, 5L);
    }

    private static long toLong(Object val) {
        if (val instanceof Number n) {
            return n.longValue();
        }
        return Long.parseLong(String.valueOf(val));
    }
}
