package com.zyneonstudios.apex.connect.server.moderation;

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Deletes audit log entries older than one year, once a day.
 */
@Component
class AuditLogCleanupJob {

    /**
     * Logger for cleanup results.
     */
    private static final Logger LOG = LoggerFactory.getLogger(AuditLogCleanupJob.class);

    /**
     * How long entries are kept.
     */
    private static final Duration RETENTION = Duration.ofDays(365);

    /**
     * Database access for the audit log.
     */
    private final AuditLogRepository repository;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the job.
     *
     * @param repository database access for the audit log
     * @param clock      application clock
     */
    AuditLogCleanupJob(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Deletes old entries. Runs daily at 03:27 UTC.
     */
    @Scheduled(cron = "0 27 3 * * *", zone = "UTC")
    void deleteOldEntries() {
        int deleted = repository.deleteOlderThan(clock.instant().minus(RETENTION));
        if (deleted > 0) {
            LOG.info("Deleted {} audit log entries older than {}", deleted, RETENTION);
        }
    }
}
