package com.zyneonstudios.apex.connect.server.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.auth.ChallengeResponse;
import com.zyneonstudios.apex.connect.protocol.auth.RefreshRequest;
import com.zyneonstudios.apex.connect.protocol.auth.SessionList;
import com.zyneonstudios.apex.connect.protocol.auth.TokenResponse;
import com.zyneonstudios.apex.connect.protocol.auth.VerifyRequest;
import com.zyneonstudios.apex.connect.protocol.moderation.RoleUpdate;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.IntegrationTestSupport;

/**
 * End-to-end tests of login, refresh, reuse detection, sessions and roles.
 */
class AuthFlowIntegrationTest extends IntegrationTestSupport {

    /**
     * Creates the test.
     */
    AuthFlowIntegrationTest() {
    }

    /**
     * Full session lifecycle: login, profile, refresh, session list, and revocation of the whole
     * session when an old refresh token is reused.
     */
    @Test
    void loginRefreshAndReuseDetection() {
        TestUser account = newAccount(true);
        ChallengeResponse challenge = challenge();
        HttpResponse<String> verified = post("/v1/auth/verify",
                new VerifyRequest(challenge.challengeId(), account.name(), "Test PC"), null);
        TokenResponse first = body(verified, TokenResponse.class);
        assertEquals(new UserProfile(account.id(), account.name(), UserRole.USER), first.user());

        assertEquals(account.id(), body(get("/v1/me", first.accessToken()), UserProfile.class).id());

        assertProblem(post("/v1/auth/verify", new VerifyRequest(challenge.challengeId(), account.name(), null), null),
                400, "challenge_invalid");

        TokenResponse second = refresh(first.refreshToken());
        assertEquals(first.sessionId(), second.sessionId());
        assertNotEquals(first.refreshToken(), second.refreshToken());

        SessionList sessions = body(get("/v1/auth/sessions", second.accessToken()), SessionList.class);
        assertEquals(1, sessions.sessions().size());
        assertTrue(sessions.sessions().getFirst().current());

        assertProblem(post("/v1/auth/refresh", new RefreshRequest(first.refreshToken()), null),
                401, "refresh_token_invalid");
        assertProblem(post("/v1/auth/refresh", new RefreshRequest(second.refreshToken()), null),
                401, "refresh_token_invalid");
        assertProblem(get("/v1/me", second.accessToken()), 401, "unauthorized");
    }

    /**
     * Accounts that are not on the allowlist cannot sign in in allowlist mode.
     */
    @Test
    void accountOutsideAllowlistIsRejected() {
        TestUser account = newAccount(false);
        assertProblem(tryLogin(account.name()), 403, "not_on_allowlist");
    }

    /**
     * A logout ends the session.
     */
    @Test
    void logoutEndsSession() {
        TestUser user = newUser(UserRole.USER);
        assertEquals(204, post("/v1/auth/logout", new RefreshRequest(user.tokens().refreshToken()), null).statusCode());
        assertProblem(get("/v1/me", user.accessToken()), 401, "unauthorized");
        assertProblem(post("/v1/auth/refresh", new RefreshRequest(user.tokens().refreshToken()), null),
                401, "refresh_token_invalid");
    }

    /**
     * Protected endpoints need a token, admin endpoints need the admin role, and a role change by
     * an admin takes effect with the user's next refresh.
     */
    @Test
    void rolesAndAccessControl() {
        assertProblem(get("/v1/me", null), 401, "unauthorized");

        TestUser user = newUser(UserRole.USER);
        TestUser admin = newUser(UserRole.ADMIN);
        assertProblem(get("/v1/admin/audit", user.accessToken()), 403, "forbidden");
        assertProblem(get("/v1/mod/bans", user.accessToken()), 403, "forbidden");

        UserProfile promoted = body(put("/v1/admin/users/" + user.id() + "/role",
                new RoleUpdate(UserRole.MODERATOR), admin.accessToken()), UserProfile.class);
        assertEquals(UserRole.MODERATOR, promoted.role());
        assertProblem(get("/v1/me", user.accessToken()), 401, "unauthorized");

        TokenResponse refreshed = refresh(user.tokens().refreshToken());
        assertEquals(UserRole.MODERATOR, refreshed.user().role());
        assertEquals(200, get("/v1/mod/bans", refreshed.accessToken()).statusCode());
        assertProblem(get("/v1/admin/audit", refreshed.accessToken()), 403, "forbidden");

        assertProblem(put("/v1/admin/users/" + admin.id() + "/role", new RoleUpdate(UserRole.USER),
                admin.accessToken()), 403, "forbidden");
    }
}
