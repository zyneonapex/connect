package com.zyneonstudios.apex.connect.server.auth;

import java.util.UUID;

/**
 * Published after sessions were ended, so that open real-time connections of these sessions are
 * closed.
 *
 * @param userId    owner of the sessions, or {@code null} if only {@code sessionId} is known
 * @param sessionId the ended session, or {@code null} if all sessions of {@code userId} ended
 */
public record SessionEndedEvent(UUID userId, UUID sessionId) {

    /**
     * Checks whether a connection of a session is affected by this event.
     *
     * @param connectionUserId    owner of the connection
     * @param connectionSessionId session of the connection
     * @return {@code true} if the connection's session ended
     */
    public boolean affects(UUID connectionUserId, UUID connectionSessionId) {
        if (sessionId != null) {
            return sessionId.equals(connectionSessionId);
        }
        return userId != null && userId.equals(connectionUserId);
    }
}
