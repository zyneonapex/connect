package com.zyneonstudios.apex.connect.server.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.auth.RefreshRequest;
import com.zyneonstudios.apex.connect.protocol.moderation.AuditPage;
import com.zyneonstudios.apex.connect.protocol.moderation.Ban;
import com.zyneonstudios.apex.connect.protocol.moderation.BanLiftRequest;
import com.zyneonstudios.apex.connect.protocol.moderation.BanList;
import com.zyneonstudios.apex.connect.protocol.moderation.BanRequest;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.IntegrationTestSupport;

/**
 * End-to-end tests of bans.
 */
class ModerationIntegrationTest extends IntegrationTestSupport {

    /**
     * Creates the test.
     */
    ModerationIntegrationTest() {
    }

    /**
     * A temporary ban ends the user's sessions and blocks login with reason and expiry; lifting it
     * restores access. Both actions are audited.
     */
    @Test
    void temporaryBanLifecycle() {
        TestUser moderator = newUser(UserRole.MODERATOR);
        TestUser user = newUser(UserRole.USER);
        Instant expiresAt = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);

        Ban ban = body(post("/v1/mod/bans", new BanRequest(user.id(), "Spam", expiresAt), moderator.accessToken()),
                Ban.class);
        assertTrue(ban.active());
        assertEquals(moderator.id(), ban.issuedBy());

        assertProblem(get("/v1/me", user.accessToken()), 401, "unauthorized");
        assertProblem(post("/v1/auth/refresh", new RefreshRequest(user.tokens().refreshToken()), null),
                401, "refresh_token_invalid");
        Map<?, ?> problem = assertProblem(tryLogin(user.name()), 403, "account_banned");
        assertEquals("Spam", problem.get("banReason"));
        assertEquals(expiresAt.toString(), problem.get("banExpiresAt"));

        BanList bans = body(get("/v1/mod/bans?userId=" + user.id(), moderator.accessToken()), BanList.class);
        assertEquals(1, bans.bans().size());

        Ban lifted = body(post("/v1/mod/bans/" + ban.id() + "/lift", new BanLiftRequest("Appeal accepted"),
                moderator.accessToken()), Ban.class);
        assertFalse(lifted.active());
        assertEquals(moderator.id(), lifted.liftedBy());
        login(user.name());
        assertProblem(post("/v1/mod/bans/" + ban.id() + "/lift", null, moderator.accessToken()), 409, "conflict");

        TestUser admin = newUser(UserRole.ADMIN);
        AuditPage audit = body(get("/v1/admin/audit?limit=200", admin.accessToken()), AuditPage.class);
        assertTrue(audit.entries().stream().anyMatch(e -> e.action().equals("ban.create")
                && user.id().toString().equals(e.targetId())));
        assertTrue(audit.entries().stream().anyMatch(e -> e.action().equals("ban.lift")
                && user.id().toString().equals(e.targetId())));
    }

    /**
     * A permanent ban has no expiry and also works for accounts that never signed in.
     */
    @Test
    void permanentBanOfUnknownAccount() {
        TestUser moderator = newUser(UserRole.MODERATOR);
        TestUser account = newAccount(true);
        Ban ban = body(post("/v1/mod/bans", new BanRequest(account.id(), "Cheating", null), moderator.accessToken()),
                Ban.class);
        assertNull(ban.expiresAt());
        Map<?, ?> problem = assertProblem(tryLogin(account.name()), 403, "account_banned");
        assertFalse(problem.containsKey("banExpiresAt"));
    }

    /**
     * Moderators cannot ban staff or themselves, and requests are validated.
     */
    @Test
    void banRules() {
        TestUser moderator = newUser(UserRole.MODERATOR);
        TestUser otherModerator = newUser(UserRole.MODERATOR);
        TestUser admin = newUser(UserRole.ADMIN);
        TestUser user = newUser(UserRole.USER);

        assertProblem(post("/v1/mod/bans", new BanRequest(admin.id(), "x", null), moderator.accessToken()),
                403, "forbidden");
        assertProblem(post("/v1/mod/bans", new BanRequest(otherModerator.id(), "x", null), moderator.accessToken()),
                403, "forbidden");
        assertProblem(post("/v1/mod/bans", new BanRequest(moderator.id(), "x", null), moderator.accessToken()),
                403, "forbidden");
        assertProblem(post("/v1/mod/bans", new BanRequest(user.id(), " ", null), moderator.accessToken()),
                400, "invalid_request");
        assertProblem(post("/v1/mod/bans", new BanRequest(user.id(), "x", Instant.now().minusSeconds(60)),
                moderator.accessToken()), 400, "invalid_request");
        assertEquals(201, post("/v1/mod/bans", new BanRequest(otherModerator.id(), "x", null),
                admin.accessToken()).statusCode());
    }
}
