package com.codingnap.naptunnel.server.ratelimit;

/**
 * Token bucket rate limit specification.
 *
 * @param requestsPerMinute sustained refill rate (requests per 60 seconds)
 * @param burst             maximum bucket capacity (tokens available immediately)
 */
public record RateLimitRule(int requestsPerMinute, int burst) {

    public RateLimitRule {
        if (requestsPerMinute <= 0) {
            throw new IllegalArgumentException("requestsPerMinute must be > 0");
        }
        if (burst <= 0) {
            throw new IllegalArgumentException("burst must be > 0");
        }
    }

    public double refillPerSecond() {
        return requestsPerMinute / 60.0d;
    }
}
