package com.zyneonstudios.apex.connect.protocol.moderation;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * An entry of the audit log.
 *
 * @param id         id of the entry; entries are ordered by it
 * @param actorId    user who performed the action, {@code null} for actions of the server itself
 * @param action     action name, for example {@code ban.create}
 * @param targetType kind of the target, for example {@code user}, may be {@code null}
 * @param targetId   id of the target, may be {@code null}
 * @param details    action-specific details
 * @param createdAt  time of the action
 */
public record AuditEntry(
        UUID id,
        UUID actorId,
        String action,
        String targetType,
        String targetId,
        Map<String, Object> details,
        Instant createdAt) {
}
