package com.codingnap.naptunnel.server.ratelimit;

/**
 * Pluggable backing store for token-bucket rate limiting (Redis or in-memory).
 */
public interface RateLimitStore {

    RateLimitDecision tryConsume(String key, RateLimitRule rule);
}
