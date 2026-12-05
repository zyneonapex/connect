package com.zyneonstudios.apex.connect.server.ratelimit;

import java.time.Duration;
import java.util.Objects;

/**
 * A token bucket policy: at most {@code capacity} actions in a burst, refilled evenly so that
 * {@code capacity} actions are possible per {@code period}.
 *
 * @param name     unique name of the policy, part of the bucket key
 * @param capacity bucket size and number of actions per period
 * @param period   time in which a full bucket is refilled
 */
public record RateLimitPolicy(String name, long capacity, Duration period) {

    /**
     * Validates the policy.
     *
     * @param name     unique name of the policy, part of the bucket key
     * @param capacity bucket size and number of actions per period
     * @param period   time in which a full bucket is refilled
     */
    public RateLimitPolicy {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(period, "period");
        if (capacity < 1) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        if (period.isNegative() || period.isZero()) {
            throw new IllegalArgumentException("period must be positive");
        }
    }
}
