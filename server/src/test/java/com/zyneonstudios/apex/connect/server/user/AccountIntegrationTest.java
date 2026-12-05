package com.zyneonstudios.apex.connect.server.user;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.chat.Conversation;
import com.zyneonstudios.apex.connect.protocol.chat.ConversationList;
import com.zyneonstudios.apex.connect.protocol.chat.MessageCreate;
import com.zyneonstudios.apex.connect.protocol.chat.MessagePage;
import com.zyneonstudios.apex.connect.protocol.realtime.CloseCodes;
import com.zyneonstudios.apex.connect.protocol.social.FriendList;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.IntegrationTestSupport;
import com.zyneonstudios.apex.connect.server.TestSocket;

/**
 * End-to-end tests of the data export and account deletion.
 */
class AccountIntegrationTest extends IntegrationTestSupport {

    /**
     * Creates the test.
     */
    AccountIntegrationTest() {
    }

    /**
     * Requests the export and unpacks it.
     *
     * @param user the user
     * @return file name to content
     */
    private Map<String, String> export(TestUser user) {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/me/export"))
                .header("Authorization", "Bearer " + user.accessToken())
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        try {
            HttpResponse<byte[]> response = HttpClient.newHttpClient().send(request,
                    HttpResponse.BodyHandlers.ofByteArray());
            assertEquals(200, response.statusCode());
            assertEquals("application/zip", response.headers().firstValue("Content-Type").orElseThrow());
            Map<String, String> files = new HashMap<>();
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(response.body()))) {
                for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    files.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
            return files;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    /**
     * The export contains every feature's file with the user's data.
     */
    @Test
    void exportContainsAllSections() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        befriend(alice, bob);
        UUID conversationId = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class).id();
        post("/v1/conversations/" + conversationId + "/messages",
                new MessageCreate(UUID.randomUUID(), "Exported text", null), alice.accessToken());

        Map<String, String> files = export(alice);
        assertTrue(files.keySet().containsAll(List.of("export.json", "profile.json", "sessions.json", "friends.json",
                "messages.json", "attachments.json", "moderation.json")), files.keySet().toString());
        assertTrue(files.get("profile.json").contains(alice.name()));
        assertTrue(files.get("friends.json").contains(bob.name()));
        assertTrue(files.get("messages.json").contains("Exported text"));
        assertTrue(files.get("sessions.json").contains("Test device"));
    }

    /**
     * Deleting an account ends its sessions, tells friends, keeps the other side's history without
     * a sender and lets the person start over with a fresh account.
     */
    @Test
    void deleteAccount() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        befriend(alice, bob);
        UUID conversationId = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class).id();
        post("/v1/conversations/" + conversationId + "/messages",
                new MessageCreate(UUID.randomUUID(), "Goodbye", null), alice.accessToken());

        try (TestSocket aliceSocket = connect(alice); TestSocket bobSocket = connect(bob)) {
            assertEquals(204, delete("/v1/me", alice.accessToken()).statusCode());
            assertEquals(alice.id().toString(), bobSocket.awaitData("friend.removed").get("userId"));
            aliceSocket.await("session.revoked");
            assertEquals(CloseCodes.SESSION_REVOKED, aliceSocket.awaitClose());
        }
        assertProblem(get("/v1/me", alice.accessToken()), 401, "unauthorized");
        assertTrue(body(get("/v1/friends", bob.accessToken()), FriendList.class).friends().isEmpty());

        Conversation conversation = body(get("/v1/conversations", bob.accessToken()), ConversationList.class)
                .conversations().getFirst();
        assertEquals(conversationId, conversation.id());
        assertEquals(1, conversation.members().size());
        assertFalse(conversation.canSend());
        MessagePage page = body(get("/v1/conversations/" + conversationId + "/messages", bob.accessToken()),
                MessagePage.class);
        assertEquals("Goodbye", page.messages().getFirst().body());
        assertNull(page.messages().getFirst().senderId());

        TestUser newAlice = new TestUser(alice.id(), alice.name(), login(alice.name()));
        assertTrue(body(get("/v1/conversations", newAlice.accessToken()), ConversationList.class)
                .conversations().isEmpty());
        befriend(newAlice, bob);
        Conversation fresh = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                newAlice.accessToken()), Conversation.class);
        assertFalse(fresh.id().equals(conversationId));
        assertTrue(fresh.canSend());
    }
}
