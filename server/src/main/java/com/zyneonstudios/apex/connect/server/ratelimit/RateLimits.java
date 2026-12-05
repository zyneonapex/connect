package com.zyneonstudios.apex.connect.server.ratelimit;

import java.time.Duration;

/**
 * The rate limit policies of the server. Values follow {@code docs/ARCHITECTURE.md}.
 */
public final class RateLimits {

    /**
     * Login challenges per client IP.
     */
    public static final RateLimitPolicy AUTH_CHALLENGE =
            new RateLimitPolicy("auth.challenge", 10, Duration.ofMinutes(1));

    /**
     * Login verifications per client IP.
     */
    public static final RateLimitPolicy AUTH_VERIFY =
            new RateLimitPolicy("auth.verify", 5, Duration.ofMinutes(1));

    /**
     * Token refreshes per client IP.
     */
    public static final RateLimitPolicy AUTH_REFRESH =
            new RateLimitPolicy("auth.refresh", 30, Duration.ofMinutes(1));

    /**
     * Calls to Mojang's {@code hasJoined}, global for the whole server.
     */
    public static final RateLimitPolicy MOJANG_HAS_JOINED =
            new RateLimitPolicy("mojang.has-joined", 300, Duration.ofMinutes(10));

    /**
     * Sent messages per user, burst limit.
     */
    public static final RateLimitPolicy MESSAGE_BURST =
            new RateLimitPolicy("message.burst", 10, Duration.ofSeconds(10));

    /**
     * Sent messages per user, sustained limit.
     */
    public static final RateLimitPolicy MESSAGE_SUSTAINED =
            new RateLimitPolicy("message.sustained", 60, Duration.ofMinutes(1));

    /**
     * Message edits and deletions per user.
     */
    public static final RateLimitPolicy MESSAGE_CHANGE =
            new RateLimitPolicy("message.change", 30, Duration.ofMinutes(1));

    /**
     * Friend requests per user.
     */
    public static final RateLimitPolicy FRIEND_REQUEST =
            new RateLimitPolicy("friend.request", 20, Duration.ofDays(1));

    /**
     * Block and unblock actions per user.
     */
    public static final RateLimitPolicy BLOCK_CHANGE =
            new RateLimitPolicy("block.change", 30, Duration.ofHours(1));

    /**
     * Reports per user.
     */
    public static final RateLimitPolicy REPORT =
            new RateLimitPolicy("report", 20, Duration.ofDays(1));

    /**
     * Typing indicators per user.
     */
    public static final RateLimitPolicy TYPING =
            new RateLimitPolicy("typing", 30, Duration.ofMinutes(1));

    /**
     * Uploads per user.
     */
    public static final RateLimitPolicy UPLOAD =
            new RateLimitPolicy("upload", 30, Duration.ofHours(1));

    /**
     * Data exports per user.
     */
    public static final RateLimitPolicy DATA_EXPORT =
            new RateLimitPolicy("data.export", 3, Duration.ofDays(1));

    /**
     * Key used for policies that apply to the whole server.
     */
    public static final String GLOBAL_KEY = "global";

    /**
     * Prevents instantiation of this constants class.
     */
    private RateLimits() {
    }
}
