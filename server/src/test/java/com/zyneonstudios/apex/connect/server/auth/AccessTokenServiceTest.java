package com.zyneonstudios.apex.connect.server.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.MutableClock;
import com.zyneonstudios.apex.connect.server.TestProperties;

/**
 * Tests for {@link AccessTokenService}.
 */
class AccessTokenServiceTest {

    /**
     * Clock controlled by the test.
     */
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-05T12:00:00Z"));

    /**
     * Service under test.
     */
    private final AccessTokenService service = new AccessTokenService(TestProperties.defaults(), clock);

    /**
     * Creates the test.
     */
    AccessTokenServiceTest() {
    }

    /**
     * An issued token resolves to its principal until it expires.
     */
    @Test
    void issuedTokenAuthenticatesUntilExpiry() {
        ApexPrincipal principal = principal(UUID.randomUUID(), UUID.randomUUID());
        IssuedAccessToken token = service.issue(principal);
        assertEquals(Instant.parse("2026-12-05T13:00:00Z"), token.expiresAt());
        assertEquals(principal, service.authenticate(token.token()).orElseThrow());
        clock.advance(Duration.ofHours(1));
        assertTrue(service.authenticate(token.token()).isEmpty());
    }

    /**
     * Unknown and malformed tokens are rejected.
     */
    @Test
    void unknownTokensAreRejected() {
        assertTrue(service.authenticate(null).isEmpty());
        assertTrue(service.authenticate("apx_at_short").isEmpty());
        assertTrue(service.authenticate(OpaqueTokens.generate("apx_at_")).isEmpty());
    }

    /**
     * Revoking a session drops only that session's tokens.
     */
    @Test
    void revokeSessionDropsOnlyThatSession() {
        UUID userId = UUID.randomUUID();
        ApexPrincipal first = principal(userId, UUID.randomUUID());
        ApexPrincipal second = principal(userId, UUID.randomUUID());
        IssuedAccessToken firstToken = service.issue(first);
        IssuedAccessToken secondToken = service.issue(second);
        service.revokeSession(first.sessionId());
        assertTrue(service.authenticate(firstToken.token()).isEmpty());
        assertEquals(second, service.authenticate(secondToken.token()).orElseThrow());
    }

    /**
     * Revoking a user drops all of the user's tokens.
     */
    @Test
    void revokeUserDropsAllSessions() {
        UUID userId = UUID.randomUUID();
        IssuedAccessToken first = service.issue(principal(userId, UUID.randomUUID()));
        IssuedAccessToken second = service.issue(principal(userId, UUID.randomUUID()));
        service.revokeUser(userId);
        assertTrue(service.authenticate(first.token()).isEmpty());
        assertTrue(service.authenticate(second.token()).isEmpty());
    }

    /**
     * Creates a principal for tests.
     *
     * @param userId    user id
     * @param sessionId session id
     * @return the principal
     */
    private static ApexPrincipal principal(UUID userId, UUID sessionId) {
        return new ApexPrincipal(userId, "Steve", UserRole.USER, sessionId, "nex-app");
    }
}
