package com.zyneonstudios.apex.connect.server.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes refresh tokens that are no longer needed once a day.
 * <p>
 * Expired tokens are kept for a week and rotated or revoked tokens for 30 days, so that reuse of a
 * stolen token is still detected during that time.
 */
@Component
class RefreshTokenCleanupJob {

    /**
     * Logger for cleanup results.
     */
    private static final Logger LOG = LoggerFactory.getLogger(RefreshTokenCleanupJob.class);

    /**
     * How long expired tokens are kept.
     */
    private static final Duration KEEP_EXPIRED = Duration.ofDays(7);

    /**
     * How long rotated or revoked tokens are kept for reuse detection.
     */
    private static final Duration KEEP_RETIRED = Duration.ofDays(30);

    /**
     * Database access for refresh tokens.
     */
    private final RefreshTokenRepository refreshTokens;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the job.
     *
     * @param refreshTokens database access for refresh tokens
     * @param clock         application clock
     */
    RefreshTokenCleanupJob(RefreshTokenRepository refreshTokens, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    /**
     * Deletes stale refresh tokens. Runs daily at 03:17 UTC.
     */
    @Scheduled(cron = "0 17 3 * * *", zone = "UTC")
    void deleteStaleTokens() {
        Instant now = clock.instant();
        int deleted = refreshTokens.deleteStale(now.minus(KEEP_EXPIRED), now.minus(KEEP_RETIRED));
        if (deleted > 0) {
            LOG.info("Deleted {} stale refresh tokens", deleted);
        }
    }
}
