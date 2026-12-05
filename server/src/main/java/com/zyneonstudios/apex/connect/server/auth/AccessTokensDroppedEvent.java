package com.zyneonstudios.apex.connect.server.auth;

import java.util.UUID;

/**
 * Published after all access tokens of a user were dropped without ending the sessions, for
 * example after a role change. Open real-time connections ask their clients to renew immediately.
 *
 * @param userId the user
 */
public record AccessTokensDroppedEvent(UUID userId) {
}
