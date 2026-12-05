package com.zyneonstudios.apex.connect.server.auth;

import java.time.Instant;
import java.util.UUID;

/**
 * A stored refresh token. Only the hash of the token itself is stored.
 *
 * @param id         id of the token row
 * @param userId     owner of the token
 * @param familyId   session the token belongs to
 * @param clientId   client application of the session
 * @param deviceName device name of the session, may be {@code null}
 * @param createdAt  time the token was issued
 * @param expiresAt  expiry of the token
 * @param rotatedAt  time the token was exchanged for a new one, or {@code null}
 * @param revokedAt  time the token was revoked, or {@code null}
 */
record RefreshTokenRecord(
        UUID id,
        UUID userId,
        UUID familyId,
        String clientId,
        String deviceName,
        Instant createdAt,
        Instant expiresAt,
        Instant rotatedAt,
        Instant revokedAt) {
}
