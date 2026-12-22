package com.codingnap.naptunnel.server.ratelimit;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InMemoryRateLimitStoreTest {

    @Test
    void enforcesBurstAndRefillsOverTime() {
        MutableClock clock = new MutableClock(1_700_000_000_000L);
        InMemoryRateLimitStore store = new InMemoryRateLimitStore(clock);
        RateLimitRule rule = new RateLimitRule(60, 3); // 1 token/sec, burst 3

        RateLimitDecision d1 = store.tryConsume("k1", rule);
        RateLimitDecision d2 = store.tryConsume("k1", rule);
        RateLimitDecision d3 = store.tryConsume("k1", rule);
        RateLimitDecision d4 = store.tryConsume("k1", rule);

        assertTrue(d1.allowed());
        assertEquals(2, d1.remaining());
        assertTrue(d2.allowed());
        assertEquals(1, d2.remaining());
        assertTrue(d3.allowed());
        assertEquals(0, d3.remaining());

        assertFalse(d4.allowed());
        assertEquals(0, d4.remaining());
        assertTrue(d4.retryAfterSeconds() >= 1);

        // Independent key is unaffected
        assertTrue(store.tryConsume("k2", rule).allowed());

        // Advance clock by 2 seconds -> refills 2 tokens
        clock.advanceMillis(2_000L);
        assertTrue(store.tryConsume("k1", rule).allowed());
        assertTrue(store.tryConsume("k1", rule).allowed());
        assertFalse(store.tryConsume("k1", rule).allowed());
    }

    private static final class MutableClock extends Clock {
        private final AtomicLong millis;

        MutableClock(long initialMillis) {
            this.millis = new AtomicLong(initialMillis);
        }

        void advanceMillis(long delta) {
            millis.addAndGet(delta);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis.get());
        }

        @Override
        public long millis() {
            return millis.get();
        }
    }
}
