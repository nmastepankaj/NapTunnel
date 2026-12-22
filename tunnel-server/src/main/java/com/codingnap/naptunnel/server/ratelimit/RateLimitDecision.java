package com.codingnap.naptunnel.server.ratelimit;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;

/**
 * Outcome of evaluating a single rate-limit bucket check.
 */
public record RateLimitDecision(
        boolean allowed,
        int limit,
        int remaining,
        long resetEpochSeconds,
        long retryAfterSeconds
) {
    public static RateLimitDecision unlimited() {
        return new RateLimitDecision(true, Integer.MAX_VALUE, Integer.MAX_VALUE, 0L, 0L);
    }

    public void applyHeaders(HttpServletResponse response) {
        if (limit == Integer.MAX_VALUE) {
            return;
        }
        response.setHeader("X-RateLimit-Limit", String.valueOf(limit));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(Math.max(0, remaining)));
        response.setHeader("X-RateLimit-Reset", String.valueOf(resetEpochSeconds));
        if (!allowed && retryAfterSeconds > 0) {
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        }
    }

    public void applyHeaders(HttpHeaders headers) {
        if (limit == Integer.MAX_VALUE) {
            return;
        }
        headers.set("X-RateLimit-Limit", String.valueOf(limit));
        headers.set("X-RateLimit-Remaining", String.valueOf(Math.max(0, remaining)));
        headers.set("X-RateLimit-Reset", String.valueOf(resetEpochSeconds));
        if (!allowed && retryAfterSeconds > 0) {
            headers.set("Retry-After", String.valueOf(retryAfterSeconds));
        }
    }
}
