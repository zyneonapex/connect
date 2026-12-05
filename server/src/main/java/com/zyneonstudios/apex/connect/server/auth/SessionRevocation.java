package com.zyneonstudios.apex.connect.server.auth;

import java.time.Clock;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * Ends sessions: revokes their refresh tokens and drops their access tokens.
 */
@Service
public class SessionRevocation {

    /**
     * Database access for refresh tokens.
     */
    private final RefreshTokenRepository refreshTokens;

    /**
     * In-memory access tokens.
     */
    private final AccessTokenService accessTokens;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Publishes {@link SessionEndedEvent} and {@link AccessTokensDroppedEvent}.
     */
    private final ApplicationEventPublisher events;

    /**
     * Creates the service.
     *
     * @param refreshTokens database access for refresh tokens
     * @param accessTokens  in-memory access tokens
     * @param clock         application clock
     * @param events        publishes session events
     */
    SessionRevocation(RefreshTokenRepository refreshTokens, AccessTokenService accessTokens, Clock clock,
                      ApplicationEventPublisher events) {
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.clock = clock;
        this.events = events;
    }

    /**
     * Ends one session regardless of its owner.
     *
     * @param sessionId id of the session
     */
    void revokeSession(UUID sessionId) {
        refreshTokens.revokeFamily(sessionId, clock.instant());
        dropSessionAccess(sessionId);
    }

    /**
     * Drops the access tokens and closes the connections of a session whose refresh tokens were
     * already revoked.
     *
     * @param sessionId id of the session
     */
    void dropSessionAccess(UUID sessionId) {
        accessTokens.revokeSession(sessionId);
        events.publishEvent(new SessionEndedEvent(null, sessionId));
    }

    /**
     * Ends one session of a user.
     *
     * @param userId    expected owner of the session
     * @param sessionId id of the session
     * @return {@code true} if the session existed and belonged to the user
     */
    boolean revokeSessionOfUser(UUID userId, UUID sessionId) {
        boolean revoked = refreshTokens.revokeFamilyOfUser(userId, sessionId, clock.instant()) > 0;
        if (revoked) {
            dropSessionAccess(sessionId);
        }
        return revoked;
    }

    /**
     * Drops all access tokens of a user without ending the sessions. The user's clients refresh
     * and pick up changes such as a new role immediately.
     *
     * @param userId Minecraft UUID of the user
     */
    public void dropAccessTokens(UUID userId) {
        accessTokens.revokeUser(userId);
        events.publishEvent(new AccessTokensDroppedEvent(userId));
    }

    /**
     * Ends all sessions of a user, for example after a ban or removal from the allowlist.
     *
     * @param userId Minecraft UUID of the user
     */
    public void revokeAllSessions(UUID userId) {
        refreshTokens.revokeAllOfUser(userId, clock.instant());
        accessTokens.revokeUser(userId);
        events.publishEvent(new SessionEndedEvent(userId, null));
    }
}
