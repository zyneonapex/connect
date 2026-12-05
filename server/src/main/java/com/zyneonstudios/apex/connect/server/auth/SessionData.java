package com.zyneonstudios.apex.connect.server.auth;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.server.user.PersonalData;

/**
 * Active sessions in the data export. Refresh tokens are deleted with the account by the database.
 */
@Component
class SessionData implements PersonalData {

    /**
     * Database access for refresh tokens.
     */
    private final RefreshTokenRepository refreshTokens;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the component.
     *
     * @param refreshTokens database access for refresh tokens
     * @param clock         application clock
     */
    SessionData(RefreshTokenRepository refreshTokens, Clock clock) {
        this.refreshTokens = refreshTokens;
        this.clock = clock;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String exportFileName() {
        return "sessions.json";
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Object export(UUID userId) {
        return refreshTokens.findActiveSessions(userId, clock.instant());
    }
}
