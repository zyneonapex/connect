package com.zyneonstudios.apex.connect.server.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.chat.Conversation;
import com.zyneonstudios.apex.connect.protocol.chat.ConversationList;
import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.protocol.chat.MessageCreate;
import com.zyneonstudios.apex.connect.protocol.chat.MessagePage;
import com.zyneonstudios.apex.connect.protocol.chat.ReadState;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.IntegrationTestSupport;
import com.zyneonstudios.apex.connect.server.TestSocket;

/**
 * End-to-end tests of direct conversations and messages.
 */
class ChatIntegrationTest extends IntegrationTestSupport {

    /**
     * Creates the test.
     */
    ChatIntegrationTest() {
    }

    /**
     * Sends a text message.
     *
     * @param user           the sender
     * @param conversationId the conversation
     * @param text           the text
     * @return the response
     */
    private HttpResponse<String> sendText(TestUser user, UUID conversationId, String text) {
        return post("/v1/conversations/" + conversationId + "/messages",
                new MessageCreate(UUID.randomUUID(), text, null), user.accessToken());
    }

    /**
     * Direct conversations need a friendship; sending creates gapless sequence numbers, repeated
     * nonces are idempotent and the receiver gets events and unread counts.
     */
    @Test
    void directMessaging() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        assertProblem(post("/v1/conversations/direct", Map.of("userId", bob.id()), alice.accessToken()),
                403, "not_friends");
        befriend(alice, bob);
        Conversation conversation = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class);
        Conversation again = body(post("/v1/conversations/direct", Map.of("userId", alice.id()),
                bob.accessToken()), Conversation.class);
        assertEquals(conversation.id(), again.id());
        assertEquals(2, conversation.members().size());
        assertTrue(conversation.canSend());

        try (TestSocket bobSocket = connect(bob)) {
            MessageCreate first = new MessageCreate(UUID.randomUUID(), "Hello Bob", null);
            HttpResponse<String> created = post("/v1/conversations/" + conversation.id() + "/messages", first,
                    alice.accessToken());
            assertEquals(201, created.statusCode(), created.body());
            Message message = body(created, Message.class);
            assertEquals(1, message.seq());
            assertEquals(first.clientNonce(), message.clientNonce());

            HttpResponse<String> repeated = post("/v1/conversations/" + conversation.id() + "/messages", first,
                    alice.accessToken());
            assertEquals(200, repeated.statusCode());
            assertEquals(message.id(), body(repeated, Message.class).id());

            Map<?, ?> event = bobSocket.awaitData("message.created");
            assertEquals("Hello Bob", event.get("body"));
            assertNull(event.get("clientNonce"));
        }
        Message second = body(sendText(bob, conversation.id(), "Hi Alice"), Message.class);
        assertEquals(2, second.seq());
        Message third = body(post("/v1/conversations/" + conversation.id() + "/messages",
                new MessageCreate(UUID.randomUUID(), "Reply", second.id()), alice.accessToken()), Message.class);
        assertEquals(second.id(), third.replyTo());

        Conversation bobsView = body(get("/v1/conversations", bob.accessToken()), ConversationList.class)
                .conversations().stream().filter(c -> c.id().equals(conversation.id())).findFirst().orElseThrow();
        assertEquals(3, bobsView.lastSeq());
        assertEquals(2, bobsView.lastReadSeq());
        assertEquals(1, bobsView.unreadCount());
        assertEquals("Reply", bobsView.lastMessage().body());

        ReadState read = body(post("/v1/conversations/" + conversation.id() + "/read", Map.of("seq", 99),
                bob.accessToken()), ReadState.class);
        assertEquals(3, read.lastReadSeq());

        MessagePage latest = body(get("/v1/conversations/" + conversation.id() + "/messages?limit=2",
                alice.accessToken()), MessagePage.class);
        assertEquals(2, latest.messages().size());
        assertEquals(2, latest.messages().getFirst().seq());
        assertTrue(latest.hasMore());
        MessagePage older = body(get("/v1/conversations/" + conversation.id() + "/messages?before=2",
                alice.accessToken()), MessagePage.class);
        assertEquals(1, older.messages().size());
        assertFalse(older.hasMore());
        MessagePage gap = body(get("/v1/conversations/" + conversation.id() + "/messages?after=1",
                alice.accessToken()), MessagePage.class);
        assertEquals(2, gap.messages().size());
        assertEquals(3, gap.messages().getLast().seq());
    }

    /**
     * Messages can be edited and deleted by their sender at any time; others cannot.
     */
    @Test
    void editAndDelete() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        befriend(alice, bob);
        UUID conversationId = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class).id();
        Message message = body(sendText(alice, conversationId, "Typo"), Message.class);
        try (TestSocket bobSocket = connect(bob)) {
            Message edited = body(patch("/v1/messages/" + message.id(), Map.of("body", "Fixed"),
                    alice.accessToken()), Message.class);
            assertEquals("Fixed", edited.body());
            assertNotNull(edited.editedAt());
            assertEquals("Fixed", bobSocket.awaitData("message.updated").get("body"));

            assertProblem(patch("/v1/messages/" + message.id(), Map.of("body", "Hacked"), bob.accessToken()),
                    403, "forbidden");
            assertProblem(delete("/v1/messages/" + message.id(), bob.accessToken()), 403, "forbidden");

            assertEquals(204, delete("/v1/messages/" + message.id(), alice.accessToken()).statusCode());
            Map<?, ?> tombstone = bobSocket.awaitData("message.deleted");
            assertNull(tombstone.get("body"));
            assertNotNull(tombstone.get("deletedAt"));
            assertEquals(204, delete("/v1/messages/" + message.id(), alice.accessToken()).statusCode());
        }
        MessagePage page = body(get("/v1/conversations/" + conversationId + "/messages", bob.accessToken()),
                MessagePage.class);
        assertEquals(1, page.messages().size());
        assertNull(page.messages().getFirst().body());
        assertProblem(patch("/v1/messages/" + message.id(), Map.of("body", "Again"), alice.accessToken()),
                409, "conflict");
    }

    /**
     * After the friendship ends the history stays readable but sending and editing are refused;
     * deleting own messages still works. Strangers see nothing.
     */
    @Test
    void readOnlyAfterFriendshipEnds() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        TestUser eve = newUser(UserRole.USER);
        befriend(alice, bob);
        UUID conversationId = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class).id();
        Message message = body(sendText(alice, conversationId, "Before"), Message.class);

        assertProblem(get("/v1/conversations/" + conversationId + "/messages", eve.accessToken()), 404, "not_found");
        assertProblem(sendText(eve, conversationId, "Intruder"), 404, "not_found");

        assertEquals(204, delete("/v1/friends/" + alice.id(), bob.accessToken()).statusCode());
        assertProblem(sendText(alice, conversationId, "After"), 403, "not_friends");
        assertProblem(patch("/v1/messages/" + message.id(), Map.of("body", "Edit"), alice.accessToken()),
                403, "not_friends");
        Conversation conversation = body(get("/v1/conversations", alice.accessToken()), ConversationList.class)
                .conversations().getFirst();
        assertEquals(conversationId, conversation.id());
        assertFalse(conversation.canSend());
        assertEquals(1, body(get("/v1/conversations/" + conversationId + "/messages", bob.accessToken()),
                MessagePage.class).messages().size());
        assertEquals(204, delete("/v1/messages/" + message.id(), alice.accessToken()).statusCode());

        befriend(alice, bob);
        assertEquals(conversationId, body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class).id());
        assertEquals(201, sendText(alice, conversationId, "Friends again").statusCode());
    }

    /**
     * Invalid input is rejected.
     */
    @Test
    void validation() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        befriend(alice, bob);
        UUID conversationId = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class).id();
        assertProblem(sendText(alice, conversationId, " "), 400, "invalid_request");
        assertProblem(sendText(alice, conversationId, "x".repeat(4001)), 400, "invalid_request");
        assertProblem(post("/v1/conversations/" + conversationId + "/messages", Map.of("body", "No nonce"),
                alice.accessToken()), 400, "invalid_request");
        assertProblem(get("/v1/conversations/" + conversationId + "/messages?limit=101", alice.accessToken()),
                400, "invalid_request");
        assertEquals(201, sendText(alice, conversationId, "x".repeat(4000)).statusCode());
    }
}
