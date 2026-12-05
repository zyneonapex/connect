package com.zyneonstudios.apex.connect.server.moderation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.chat.Conversation;
import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.protocol.chat.MessageCreate;
import com.zyneonstudios.apex.connect.protocol.moderation.AuditPage;
import com.zyneonstudios.apex.connect.protocol.moderation.Report;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportCreate;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportList;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportReason;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportReceipt;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportResolution;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportStatus;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.IntegrationTestSupport;

/**
 * End-to-end tests of reports.
 */
class ReportIntegrationTest extends IntegrationTestSupport {

    /**
     * Creates the test.
     */
    ReportIntegrationTest() {
    }

    /**
     * A report keeps a snapshot of the reported message even after the sender deleted it; a
     * moderator resolves it once and the resolution is audited.
     */
    @Test
    void reportWithEvidence() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        TestUser moderator = newUser(UserRole.MODERATOR);
        befriend(alice, bob);
        UUID conversationId = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class).id();
        Message insult = body(post("/v1/conversations/" + conversationId + "/messages",
                new MessageCreate(UUID.randomUUID(), "You are terrible", null), bob.accessToken()), Message.class);

        ReportReceipt receipt = body(post("/v1/reports", new ReportCreate(bob.id(), ReportReason.HARASSMENT,
                "Insults", conversationId, List.of(insult.id())), alice.accessToken()), ReportReceipt.class);
        assertEquals(204, delete("/v1/messages/" + insult.id(), bob.accessToken()).statusCode());

        assertProblem(get("/v1/mod/reports", alice.accessToken()), 403, "forbidden");
        ReportList open = body(get("/v1/mod/reports?limit=200", moderator.accessToken()), ReportList.class);
        assertTrue(open.reports().stream().anyMatch(r -> r.id().equals(receipt.id())));

        Report report = body(get("/v1/mod/reports/" + receipt.id(), moderator.accessToken()), Report.class);
        assertEquals(alice.id(), report.reporterId());
        assertEquals("You are terrible", report.evidence().reported().getFirst().body());
        assertNull(report.evidence().reported().getFirst().clientNonce());
        assertEquals(1, report.evidence().context().size());
        assertEquals(2, report.evidence().users().size());

        Report resolved = body(post("/v1/mod/reports/" + receipt.id() + "/resolve",
                new ReportResolution(ReportStatus.RESOLVED, "Warned"), moderator.accessToken()), Report.class);
        assertEquals(ReportStatus.RESOLVED, resolved.status());
        assertEquals(moderator.id(), resolved.resolvedBy());
        assertProblem(post("/v1/mod/reports/" + receipt.id() + "/resolve",
                new ReportResolution(ReportStatus.DISMISSED, null), moderator.accessToken()), 409, "conflict");

        TestUser admin = newUser(UserRole.ADMIN);
        AuditPage audit = body(get("/v1/admin/audit?limit=200", admin.accessToken()), AuditPage.class);
        assertTrue(audit.entries().stream().anyMatch(e -> e.action().equals("report.resolved")
                && bob.id().toString().equals(e.targetId())));
    }

    /**
     * Reports about foreign conversations or with messages of another conversation are refused.
     */
    @Test
    void reportValidation() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        TestUser eve = newUser(UserRole.USER);
        befriend(alice, bob);
        UUID conversationId = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class).id();

        assertProblem(post("/v1/reports", new ReportCreate(bob.id(), ReportReason.SPAM, null, conversationId,
                List.of()), eve.accessToken()), 404, "not_found");
        assertProblem(post("/v1/reports", new ReportCreate(bob.id(), ReportReason.SPAM, null, conversationId,
                List.of(UUID.randomUUID())), alice.accessToken()), 400, "invalid_request");
        assertProblem(post("/v1/reports", new ReportCreate(alice.id(), ReportReason.SPAM, null, null, null),
                alice.accessToken()), 400, "invalid_request");
        assertProblem(post("/v1/reports", Map.of("userId", bob.id(), "reason", "nonsense"), alice.accessToken()),
                400, "invalid_request");
        assertEquals(201, post("/v1/reports", new ReportCreate(bob.id(), ReportReason.OTHER, "Profile", null, null),
                alice.accessToken()).statusCode());
    }
}
