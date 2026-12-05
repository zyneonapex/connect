package com.zyneonstudios.apex.connect.server.auth;

import java.util.UUID;

import com.zyneonstudios.apex.connect.protocol.user.UserRole;

/**
 * The authenticated caller of a request.
 *
 * @param userId    Minecraft UUID of the user
 * @param name      Minecraft name at the time of login or refresh
 * @param role      role at the time of login or refresh
 * @param sessionId id of the session (refresh token family)
 * @param clientId  client application of the session
 */
public record ApexPrincipal(UUID userId, String name, UserRole role, UUID sessionId, String clientId) {
}
