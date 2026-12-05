package com.zyneonstudios.apex.connect.protocol.moderation;

import java.time.Instant;
import java.util.UUID;

/**
 * Bans an account.
 *
 * @param userId    Minecraft UUID of the account; it does not need to have signed in before
 * @param reason    reason shown to the banned user, 1 to 500 characters
 * @param expiresAt end of a temporary ban, or {@code null} for a permanent ban
 */
public record BanRequest(UUID userId, String reason, Instant expiresAt) {
}
