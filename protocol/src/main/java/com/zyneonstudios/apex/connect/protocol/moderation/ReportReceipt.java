package com.zyneonstudios.apex.connect.protocol.moderation;

import java.time.Instant;
import java.util.UUID;

/**
 * Confirmation that a report was stored.
 *
 * @param id        id of the report
 * @param createdAt time the report was stored
 */
public record ReportReceipt(UUID id, Instant createdAt) {
}
