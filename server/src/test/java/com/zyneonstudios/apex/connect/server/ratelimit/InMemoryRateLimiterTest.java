package com.zyneonstudios.apex.connect.server.ratelimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.server.error.ApexException;

/**
 * Tests for {@link InMemoryRateLimiter}.
 */
class InMemoryRateLimiterTest {

    /**
     * Policy that allows two actions per second.
     */
    private static final RateLimitPolicy TWO_PER_SECOND = new RateLimitPolicy("test", 2, Duration.ofSeconds(1));

    /**
     * Fake time in nanoseconds.
     */
    private final AtomicLong nanos = new AtomicLong(1_000_000_000L);

    /**
     * Limiter under test.
     */
    private final InMemoryRateLimiter limiter = new InMemoryRateLimiter(nanos::get);

    /**
     * Creates the test.
     */
    InMemoryRateLimiterTest() {
    }

    /**
     * A full bucket allows a burst up to its capacity and then reports the wait time.
     */
    @Test
    void allowsBurstThenReportsWaitTime() {
        assertTrue(limiter.tryConsume(TWO_PER_SECOND, "a").isEmpty());
        assertTrue(limiter.tryConsume(TWO_PER_SECOND, "a").isEmpty());
        Optional<Duration> wait = limiter.tryConsume(TWO_PER_SECOND, "a");
        assertEquals(Optional.of(Duration.ofMillis(500)), wait);
    }

    /**
     * Tokens are refilled over time.
     */
    @Test
    void refillsOverTime() {
        limiter.tryConsume(TWO_PER_SECOND, "a");
        limiter.tryConsume(TWO_PER_SECOND, "a");
        nanos.addAndGet(Duration.ofMillis(500).toNanos());
        assertTrue(limiter.tryConsume(TWO_PER_SECOND, "a").isEmpty());
    }

    /**
     * Different keys have independent buckets.
     */
    @Test
    void keysAreIndependent() {
        limiter.tryConsume(TWO_PER_SECOND, "a");
        limiter.tryConsume(TWO_PER_SECOND, "a");
        assertTrue(limiter.tryConsume(TWO_PER_SECOND, "b").isEmpty());
    }

    /**
     * {@link RateLimiter#consume} throws {@code rate_limited} with a retry delay.
     */
    @Test
    void consumeThrowsWhenExceeded() {
        limiter.consume(TWO_PER_SECOND, "a");
        limiter.consume(TWO_PER_SECOND, "a");
        ApexException exception = assertThrows(ApexException.class, () -> limiter.consume(TWO_PER_SECOND, "a"));
        assertEquals(ErrorCode.RATE_LIMITED, exception.code());
        assertEquals(Duration.ofMillis(500), exception.retryAfter());
    }
}
