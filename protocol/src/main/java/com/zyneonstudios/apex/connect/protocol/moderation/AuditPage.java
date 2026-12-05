package com.zyneonstudios.apex.connect.protocol.moderation;

import java.util.List;
import java.util.UUID;

/**
 * A page of the audit log.
 *
 * @param entries entries, newest first
 * @param next    value for the {@code before} parameter of the next page, {@code null} if this is
 *                the last page
 */
public record AuditPage(List<AuditEntry> entries, UUID next) {
}
