package com.zyneonstudios.apex.connect.server.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.access.AccessMode;
import com.zyneonstudios.apex.connect.protocol.access.AccessModeSetting;
import com.zyneonstudios.apex.connect.protocol.access.AccessModeUpdate;
import com.zyneonstudios.apex.connect.protocol.access.Allowlist;
import com.zyneonstudios.apex.connect.protocol.access.AllowlistEntry;
import com.zyneonstudios.apex.connect.protocol.access.AllowlistUpdate;
import com.zyneonstudios.apex.connect.protocol.auth.RefreshRequest;
import com.zyneonstudios.apex.connect.protocol.moderation.AuditPage;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.IntegrationTestSupport;

/**
 * End-to-end tests of the access mode and the allowlist.
 */
class AccessIntegrationTest extends IntegrationTestSupport {

    /**
     * Creates the test.
     */
    AccessIntegrationTest() {
    }

    /**
     * In open mode everyone may sign in; switching back to allowlist mode ends the sessions of
     * unlisted users.
     */
    @Test
    void openModeAndSwitchBack() {
        TestUser admin = newUser(UserRole.ADMIN);
        TestUser outsider = newAccount(false);
        try {
            AccessModeSetting open = body(put("/v1/admin/access/mode", new AccessModeUpdate(AccessMode.OPEN),
                    admin.accessToken()), AccessModeSetting.class);
            assertEquals(AccessMode.OPEN, open.mode());
            assertEquals(admin.id(), open.changedBy());

            var tokens = login(outsider.name());
            assertEquals(200, get("/v1/me", tokens.accessToken()).statusCode());

            body(put("/v1/admin/access/mode", new AccessModeUpdate(AccessMode.ALLOWLIST), admin.accessToken()),
                    AccessModeSetting.class);
            assertProblem(get("/v1/me", tokens.accessToken()), 401, "unauthorized");
            assertProblem(post("/v1/auth/refresh", new RefreshRequest(tokens.refreshToken()), null),
                    401, "refresh_token_invalid");
            assertProblem(tryLogin(outsider.name()), 403, "not_on_allowlist");
            assertEquals(200, get("/v1/me", admin.accessToken()).statusCode());
        } finally {
            put("/v1/admin/access/mode", new AccessModeUpdate(AccessMode.ALLOWLIST), admin.accessToken());
        }
    }

    /**
     * Moderators and admins are admitted even when they are not on the allowlist.
     */
    @Test
    void staffBypassesAllowlist() {
        TestUser moderator = newUser(UserRole.MODERATOR);
        jdbc.sql("DELETE FROM access_allowlist WHERE user_id = :id").param("id", moderator.id()).update();
        login(moderator.name());
    }

    /**
     * Admins manage the allowlist; removing a user ends the user's sessions, and every change is
     * written to the audit log.
     */
    @Test
    void allowlistManagement() {
        TestUser admin = newUser(UserRole.ADMIN);
        TestUser account = newAccount(false);

        AllowlistEntry entry = body(put("/v1/admin/access/allowlist/" + account.id(), new AllowlistUpdate("friend"),
                admin.accessToken()), AllowlistEntry.class);
        assertEquals("friend", entry.note());
        assertEquals(admin.id(), entry.addedBy());
        Allowlist allowlist = body(get("/v1/admin/access/allowlist", admin.accessToken()), Allowlist.class);
        assertTrue(allowlist.entries().stream().anyMatch(e -> e.userId().equals(account.id())));

        var tokens = login(account.name());
        assertEquals(204, delete("/v1/admin/access/allowlist/" + account.id(), admin.accessToken()).statusCode());
        assertProblem(get("/v1/me", tokens.accessToken()), 401, "unauthorized");
        assertProblem(delete("/v1/admin/access/allowlist/" + account.id(), admin.accessToken()), 404, "not_found");

        AuditPage audit = body(get("/v1/admin/audit?limit=200", admin.accessToken()), AuditPage.class);
        assertTrue(audit.entries().stream().anyMatch(e -> e.action().equals("allowlist.add")
                && account.id().toString().equals(e.targetId())));
        assertTrue(audit.entries().stream().anyMatch(e -> e.action().equals("allowlist.remove")
                && account.id().toString().equals(e.targetId())));
    }
}
