package com.codingnap.naptunnel.server.ratelimit;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory token bucket store used for tests and as a local fallback
 * if Redis is temporarily unavailable.
 */
@Component
public class InMemoryRateLimitStore implements RateLimitStore {

    private static final long STALE_EVICT_MS = 10 * 60 * 1000L; // 10 minutes

    private final ConcurrentHashMap<String, BucketState> buckets = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryRateLimitStore() {
        this(Clock.systemUTC());
    }

    InMemoryRateLimitStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public RateLimitDecision tryConsume(String key, RateLimitRule rule) {
        long nowMs = clock.millis();
        BucketState state = buckets.computeIfAbsent(key, k -> new BucketState(rule.burst(), nowMs));
        return state.tryConsume(nowMs, rule);
    }

    public void clear() {
        buckets.clear();
    }

    @Scheduled(fixedDelay = 300_000L)
    public void evictStaleBuckets() {
        long cutoff = clock.millis() - STALE_EVICT_MS;
        buckets.entrySet().removeIf(entry -> entry.getValue().lastAccessMs() < cutoff);
    }

    private static final class BucketState {
        private double tokens;
        private long lastRefillMs;
        private volatile long lastAccessMs;

        BucketState(double initialTokens, long nowMs) {
            this.tokens = initialTokens;
            this.lastRefillMs = nowMs;
            this.lastAccessMs = nowMs;
        }

        long lastAccessMs() {
            return lastAccessMs;
        }

        synchronized RateLimitDecision tryConsume(long nowMs, RateLimitRule rule) {
            double capacity = rule.burst();
            double rate = rule.refillPerSecond();
            double elapsedSec = Math.max(0.0d, (nowMs - lastRefillMs) / 1000.0d);

            tokens = Math.min(capacity, tokens + (elapsedSec * rate));
            lastRefillMs = nowMs;
            lastAccessMs = nowMs;

            boolean allowed;
            long retryAfter = 0L;
            if (tokens >= 1.0d) {
                tokens -= 1.0d;
                allowed = true;
            } else {
                allowed = false;
                double deficit = 1.0d - tokens;
                retryAfter = Math.max(1L, (long) Math.ceil(deficit / rate));
            }

            long fillTimeSec = (long) Math.ceil((capacity - tokens) / rate);
            long resetEpoch = (nowMs / 1000L) + fillTimeSec;
            int remaining = (int) Math.floor(Math.max(0.0d, tokens));

            return new RateLimitDecision(allowed, rule.requestsPerMinute(), remaining, resetEpoch, retryAfter);
        }
    }
}
