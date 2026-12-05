package com.zyneonstudios.apex.connect.server.ratelimit;

import java.time.Duration;
import java.util.Optional;
import java.util.function.LongSupplier;

import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * Rate limiter that keeps its buckets in memory. Suitable for a single server instance.
 */
@Component
public class InMemoryRateLimiter implements RateLimiter {

    /**
     * Buckets by policy name and key. Idle buckets are evicted; an evicted bucket starts full.
     */
    private final Cache<String, TokenBucket> buckets = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(1))
            .maximumSize(200_000)
            .build();

    /**
     * Source of the current time in nanoseconds.
     */
    private final LongSupplier nanoTime;

    /**
     * Creates a limiter that uses {@link System#nanoTime()}.
     */
    public InMemoryRateLimiter() {
        this(System::nanoTime);
    }

    /**
     * Creates a limiter with a custom time source.
     *
     * @param nanoTime source of the current time in nanoseconds
     */
    InMemoryRateLimiter(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<Duration> tryConsume(RateLimitPolicy policy, String key) {
        long now = nanoTime.getAsLong();
        TokenBucket bucket = buckets.get(policy.name() + '|' + key, ignored -> new TokenBucket(policy, now));
        long waitNanos = bucket.tryTake(now);
        return waitNanos == 0 ? Optional.empty() : Optional.of(Duration.ofNanos(waitNanos));
    }
}
