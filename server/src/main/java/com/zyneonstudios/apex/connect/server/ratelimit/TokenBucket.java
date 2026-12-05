package com.zyneonstudios.apex.connect.server.ratelimit;

/**
 * A thread-safe token bucket that refills continuously.
 */
final class TokenBucket {

    /**
     * Maximum number of tokens.
     */
    private final double capacity;

    /**
     * Tokens added per nanosecond.
     */
    private final double refillPerNano;

    /**
     * Currently available tokens.
     */
    private double tokens;

    /**
     * Time of the last refill in nanoseconds.
     */
    private long lastRefillNanos;

    /**
     * Creates a full bucket.
     *
     * @param policy   the policy that defines capacity and refill rate
     * @param nowNanos current time in nanoseconds
     */
    TokenBucket(RateLimitPolicy policy, long nowNanos) {
        this.capacity = policy.capacity();
        this.refillPerNano = policy.capacity() / (double) policy.period().toNanos();
        this.tokens = capacity;
        this.lastRefillNanos = nowNanos;
    }

    /**
     * Tries to take one token.
     *
     * @param nowNanos current time in nanoseconds
     * @return {@code 0} if a token was taken, otherwise the nanoseconds until one is available
     */
    synchronized long tryTake(long nowNanos) {
        long elapsed = Math.max(0, nowNanos - lastRefillNanos);
        tokens = Math.min(capacity, tokens + elapsed * refillPerNano);
        lastRefillNanos = nowNanos;
        if (tokens >= 1.0) {
            tokens -= 1.0;
            return 0;
        }
        return (long) Math.ceil((1.0 - tokens) / refillPerNano);
    }
}
