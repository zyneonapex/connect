package com.zyneonstudios.apex.connect.server.auth;

import java.time.Instant;
import java.util.UUID;

/**
 * An active session, derived from the newest valid refresh token of a token family.
 *
 * @param id          id of the session (token family)
 * @param clientId    client application of the session
 * @param deviceName  device name of the session, may be {@code null}
 * @param createdAt   time of the login that started the session
 * @param refreshedAt time the newest token was issued
 */
record ActiveSession(UUID id, String clientId, String deviceName, Instant createdAt, Instant refreshedAt) {
}
