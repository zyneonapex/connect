package com.zyneonstudios.apex.connect.protocol.access;

import java.time.Instant;
import java.util.UUID;

/**
 * A Minecraft account on the allowlist.
 *
 * @param userId  Minecraft UUID of the account
 * @param note    optional note for admins
 * @param addedAt time the account was added
 * @param addedBy admin who added the account, {@code null} if unknown
 */
public record AllowlistEntry(UUID userId, String note, Instant addedAt, UUID addedBy) {
}
