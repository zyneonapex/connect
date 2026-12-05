package com.zyneonstudios.apex.connect.server.moderation;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.zyneonstudios.apex.connect.protocol.moderation.AuditEntry;
import com.zyneonstudios.apex.connect.protocol.moderation.AuditPage;

/**
 * Records moderation and admin actions. Entries are append-only.
 */
@Service
public class AuditLog {

    /**
     * Maximum page size when reading the log.
     */
    static final int MAX_PAGE_SIZE = 200;

    /**
     * Database access for the audit log.
     */
    private final AuditLogRepository repository;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param repository database access for the audit log
     * @param clock      application clock
     */
    AuditLog(AuditLogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Records an action.
     *
     * @param actorId    user who performed the action, {@code null} for the server itself
     * @param action     action name, for example {@code ban.create}
     * @param targetType kind of the target, for example {@code user}, may be {@code null}
     * @param targetId   id of the target, may be {@code null}
     * @param details    action-specific details; must not contain secrets or message contents
     */
    public void record(UUID actorId, String action, String targetType, Object targetId, Map<String, ?> details) {
        repository.insert(actorId, action, targetType, targetId == null ? null : targetId.toString(), details,
                clock.instant());
    }

    /**
     * Reads a page of the log.
     *
     * @param before only entries older than this entry, or {@code null} for the newest entries
     * @param limit  requested page size, capped at {@link #MAX_PAGE_SIZE}
     * @return the page
     */
    AuditPage page(UUID before, int limit) {
        int size = Math.clamp(limit, 1, MAX_PAGE_SIZE);
        List<AuditEntry> entries = repository.findPage(before, size + 1);
        if (entries.size() <= size) {
            return new AuditPage(entries, null);
        }
        List<AuditEntry> page = entries.subList(0, size);
        return new AuditPage(List.copyOf(page), page.getLast().id());
    }
}
