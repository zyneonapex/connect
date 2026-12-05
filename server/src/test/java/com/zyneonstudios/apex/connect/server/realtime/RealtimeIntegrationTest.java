package com.zyneonstudios.apex.connect.server.realtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.auth.LogoutRequest;
import com.zyneonstudios.apex.connect.protocol.auth.TokenResponse;
import com.zyneonstudios.apex.connect.protocol.chat.Conversation;
import com.zyneonstudios.apex.connect.protocol.realtime.CloseCodes;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.IntegrationTestSupport;
import com.zyneonstudios.apex.connect.server.TestSocket;

/**
 * End-to-end tests of the WebSocket endpoint.
 */
class RealtimeIntegrationTest extends IntegrationTestSupport {

    /**
     * Creates the test.
     */
    RealtimeIntegrationTest() {
    }

    /**
     * The handshake needs a valid access token; {@code hello} describes the session.
     */
    @Test
    void helloAndAuthentication() {
        TestUser alice = newUser(UserRole.USER);
        assertEquals(401, get("/v1/ws", null).statusCode());
        try (TestSocket socket = TestSocket.connect(port, alice.accessToken(), json)) {
            Map<?, ?> hello = socket.awaitData("hello");
            assertEquals(alice.id().toString(), ((Map<?, ?>) hello.get("user")).get("id"));
            assertEquals(65536, ((Map<?, ?>) hello.get("limits")).get("maxFrameBytes"));
            assertNotNull(hello.get("accessTokenExpiresAt"));
        }
    }

    /**
     * Unknown operations and malformed frames produce {@code error} events with the operation's ref.
     */
    @Test
    void operationErrors() {
        TestUser alice = newUser(UserRole.USER);
        try (TestSocket socket = connect(alice)) {
            socket.send("transfer.announce", "r1", Map.of());
            Map<?, ?> error = socket.await("error");
            assertEquals("r1", error.get("ref"));
            assertEquals("unsupported_operation", ((Map<?, ?>) error.get("data")).get("code"));

            socket.send("typing", "r2", Map.of("conversationId", UUID.randomUUID()));
            Map<?, ?> notMember = socket.await("error");
            assertEquals("r2", notMember.get("ref"));
            assertEquals("not_found", ((Map<?, ?>) notMember.get("data")).get("code"));
        }
    }

    /**
     * Typing indicators reach the other member, not the sender.
     */
    @Test
    void typing() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        befriend(alice, bob);
        UUID conversationId = body(post("/v1/conversations/direct", Map.of("userId", bob.id()),
                alice.accessToken()), Conversation.class).id();
        try (TestSocket aliceSocket = connect(alice); TestSocket bobSocket = connect(bob)) {
            aliceSocket.send("typing", null, Map.of("conversationId", conversationId));
            Map<?, ?> typing = bobSocket.awaitData("typing");
            assertEquals(alice.id().toString(), typing.get("userId"));
            assertEquals(conversationId.toString(), typing.get("conversationId"));
        }
    }

    /**
     * A renewed token of the same session is accepted; a token of another session is not.
     */
    @Test
    void authRenew() {
        TestUser alice = newUser(UserRole.USER);
        TokenResponse other = login(alice.name());
        try (TestSocket socket = connect(alice)) {
            TokenResponse renewed = refresh(alice.tokens().refreshToken());
            socket.send("auth.renew", "a1", Map.of("accessToken", renewed.accessToken()));
            Map<?, ?> ok = socket.await("auth.renewed");
            assertEquals("a1", ok.get("ref"));

            socket.send("auth.renew", "a2", Map.of("accessToken", other.accessToken()));
            Map<?, ?> error = socket.await("error");
            assertEquals("unauthorized", ((Map<?, ?>) error.get("data")).get("code"));
        }
    }

    /**
     * Logging out sends {@code session.revoked} and closes the connection.
     */
    @Test
    void logoutClosesConnection() {
        TestUser alice = newUser(UserRole.USER);
        try (TestSocket socket = connect(alice)) {
            post("/v1/auth/logout", new LogoutRequest(alice.tokens().refreshToken()), null);
            socket.await("session.revoked");
            assertEquals(CloseCodes.SESSION_REVOKED, socket.awaitClose());
        }
    }

    /**
     * A sixth connection of the same user is refused.
     */
    @Test
    void connectionLimit() {
        TestUser alice = newUser(UserRole.USER);
        List<TestSocket> sockets = new ArrayList<>();
        try {
            for (int i = 0; i < 5; i++) {
                sockets.add(connect(alice));
            }
            TestSocket sixth = TestSocket.connect(port, alice.accessToken(), json);
            sockets.add(sixth);
            assertEquals(CloseCodes.POLICY_VIOLATION, sixth.awaitClose());
        } finally {
            sockets.forEach(TestSocket::close);
        }
    }
}
