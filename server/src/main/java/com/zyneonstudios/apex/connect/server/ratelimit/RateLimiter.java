package com.zyneonstudios.apex.connect.server.ratelimit;

import java.time.Duration;
import java.util.Optional;

import com.zyneonstudios.apex.connect.server.error.ApexException;

/**
 * Limits how often an action may be performed per key (for example per user or per IP).
 */
public interface RateLimiter {

    /**
     * Tries to consume one action from the bucket of a key.
     *
     * @param policy the policy to apply
     * @param key    the key, for example a user id or an IP address
     * @return empty if the action is allowed, otherwise the time until it would be allowed
     */
    Optional<Duration> tryConsume(RateLimitPolicy policy, String key);

    /**
     * Consumes one action or fails with {@code 429 rate_limited}.
     *
     * @param policy the policy to apply
     * @param key    the key, for example a user id or an IP address
     * @throws ApexException if the limit is exceeded
     */
    default void consume(RateLimitPolicy policy, String key) {
        tryConsume(policy, key).ifPresent(retryAfter -> {
            throw ApexException.rateLimited(retryAfter);
        });
    }
}
