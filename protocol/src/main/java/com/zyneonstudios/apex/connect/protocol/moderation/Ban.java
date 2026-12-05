package com.zyneonstudios.apex.connect.protocol.moderation;

import java.time.Instant;
import java.util.UUID;

/**
 * A ban.
 *
 * @param id         id of the ban
 * @param userId     Minecraft UUID of the banned account
 * @param reason     reason shown to the banned user
 * @param createdAt  time the ban was issued
 * @param expiresAt  end of a temporary ban, {@code null} for a permanent ban
 * @param issuedBy   moderator who issued the ban, {@code null} if unknown
 * @param liftedAt   time the ban was lifted, {@code null} if it was not lifted
 * @param liftedBy   moderator who lifted the ban, {@code null} if not lifted or unknown
 * @param liftReason reason for lifting the ban, may be {@code null}
 * @param active     whether the ban currently applies
 */
public record Ban(
        UUID id,
        UUID userId,
        String reason,
        Instant createdAt,
        Instant expiresAt,
        UUID issuedBy,
        Instant liftedAt,
        UUID liftedBy,
        String liftReason,
        boolean active) {
}
