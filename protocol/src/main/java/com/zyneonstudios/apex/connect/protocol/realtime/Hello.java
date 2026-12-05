package com.zyneonstudios.apex.connect.protocol.realtime;

import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import java.time.Instant;
import java.util.UUID;

/**
 * Data of the {@code hello} event, sent once after the connection is established.
 *
 * @param sessionId            id of the session the connection belongs to
 * @param user                 the signed-in user
 * @param serverTime           current server time
 * @param accessTokenExpiresAt expiry of the access token used for the connection
 * @param limits               limits of the connection
 */
public record Hello(
        UUID sessionId,
        UserProfile user,
        Instant serverTime,
        Instant accessTokenExpiresAt,
        ConnectionLimits limits) {
}
