/**
 * Rate limiting with token buckets.
 * <p>
 * The beta uses {@link com.zyneonstudios.apex.connect.server.ratelimit.InMemoryRateLimiter}; a
 * shared implementation can replace it behind
 * {@link com.zyneonstudios.apex.connect.server.ratelimit.RateLimiter} when the server scales out.
 */
package com.zyneonstudios.apex.connect.server.ratelimit;
