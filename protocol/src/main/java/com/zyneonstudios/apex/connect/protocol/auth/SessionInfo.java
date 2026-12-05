package com.zyneonstudios.apex.connect.protocol.auth;

import java.time.Instant;
import java.util.UUID;

/**
 * An active session of the current user.
 *
 * @param id         id of the session
 * @param clientId   client application that created the session
 * @param deviceName device name given at login, may be {@code null}
 * @param createdAt  time of the login that created the session
 * @param lastUsedAt time of the last token refresh, may be {@code null}
 * @param current    whether this is the session of the request's access token
 */
public record SessionInfo(
        UUID id,
        String clientId,
        String deviceName,
        Instant createdAt,
        Instant lastUsedAt,
        boolean current) {
}
