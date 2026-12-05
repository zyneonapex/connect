package com.zyneonstudios.apex.connect.server.social;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.zyneonstudios.apex.connect.protocol.presence.PresenceStatus;
import com.zyneonstudios.apex.connect.protocol.social.BlockList;
import com.zyneonstudios.apex.connect.protocol.social.Friend;
import com.zyneonstudios.apex.connect.protocol.social.FriendList;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequestDirection;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequestOutcome;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequestResult;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.protocol.user.UserSettings;
import com.zyneonstudios.apex.connect.server.IntegrationTestSupport;
import com.zyneonstudios.apex.connect.server.TestSocket;

/**
 * End-to-end tests of friend requests, friendships and blocks.
 */
class SocialIntegrationTest extends IntegrationTestSupport {

    /**
     * Creates the test.
     */
    SocialIntegrationTest() {
    }

    /**
     * A request by name shows up on both sides and over the WebSocket; accepting makes both users
     * friends.
     */
    @Test
    void requestByNameAndAccept() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        try (TestSocket bobSocket = connect(bob); TestSocket aliceSocket = connect(alice)) {
            FriendRequestResult result = body(post("/v1/friends/requests",
                    Map.of("name", bob.name().toUpperCase()), alice.accessToken()), FriendRequestResult.class);
            assertEquals(FriendRequestOutcome.PENDING, result.outcome());
            assertEquals(bob.id(), result.user().id());

            Map<?, ?> received = bobSocket.awaitData("friend.request.created");
            assertEquals("incoming", received.get("direction"));
            assertEquals(alice.id().toString(), ((Map<?, ?>) received.get("user")).get("id"));
            assertEquals("outgoing", aliceSocket.awaitData("friend.request.created").get("direction"));

            FriendList bobs = body(get("/v1/friends", bob.accessToken()), FriendList.class);
            assertEquals(1, bobs.requests().size());
            assertEquals(FriendRequestDirection.INCOMING, bobs.requests().getFirst().direction());

            Friend friend = body(post("/v1/friends/requests/" + alice.id() + "/accept", null, bob.accessToken()),
                    Friend.class);
            assertEquals(alice.id(), friend.user().id());
            assertEquals(PresenceStatus.ONLINE, friend.presence().status());
            aliceSocket.awaitData("friend.added");

            FriendList alices = body(get("/v1/friends", alice.accessToken()), FriendList.class);
            assertEquals(1, alices.friends().size());
            assertTrue(alices.requests().isEmpty());
            assertEquals(PresenceStatus.ONLINE, alices.friends().getFirst().presence().status());
        }
    }

    /**
     * Sending a request to a user who already sent one makes both friends immediately; sending it
     * twice is idempotent.
     */
    @Test
    void crossingRequestsAccept() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        assertEquals(FriendRequestOutcome.PENDING, body(post("/v1/friends/requests", Map.of("userId", bob.id()),
                alice.accessToken()), FriendRequestResult.class).outcome());
        assertEquals(FriendRequestOutcome.PENDING, body(post("/v1/friends/requests", Map.of("userId", bob.id()),
                alice.accessToken()), FriendRequestResult.class).outcome());
        assertEquals(FriendRequestOutcome.ACCEPTED, body(post("/v1/friends/requests", Map.of("userId", alice.id()),
                bob.accessToken()), FriendRequestResult.class).outcome());
        assertProblem(post("/v1/friends/requests", Map.of("userId", alice.id()), bob.accessToken()), 409, "conflict");
    }

    /**
     * Unknown users, users who accept no requests and users with a block all produce the same
     * {@code 404}.
     */
    @Test
    void unreachableReceiversLookTheSame() {
        TestUser alice = newUser(UserRole.USER);
        TestUser closed = newUser(UserRole.USER);
        TestUser blocker = newUser(UserRole.USER);
        UserSettings settings = body(patch("/v1/me/settings", Map.of("friendRequestsFrom", "nobody"),
                closed.accessToken()), UserSettings.class);
        assertEquals("nobody", settings.friendRequestsFrom().code());
        assertEquals(204, put("/v1/blocks/" + alice.id(), null, blocker.accessToken()).statusCode());

        Map<?, ?> unknown = assertProblem(post("/v1/friends/requests", Map.of("name", "nobodyhere42"),
                alice.accessToken()), 404, "not_found");
        Map<?, ?> disabled = assertProblem(post("/v1/friends/requests", Map.of("userId", closed.id()),
                alice.accessToken()), 404, "not_found");
        Map<?, ?> blocked = assertProblem(post("/v1/friends/requests", Map.of("userId", blocker.id()),
                alice.accessToken()), 404, "not_found");
        assertEquals(unknown.get("detail"), disabled.get("detail"));
        assertEquals(unknown.get("detail"), blocked.get("detail"));

        assertProblem(post("/v1/friends/requests", Map.of("userId", alice.id(), "name", alice.name()),
                alice.accessToken()), 400, "invalid_request");
        assertProblem(post("/v1/friends/requests", Map.of("userId", alice.id()), alice.accessToken()),
                400, "invalid_request");
    }

    /**
     * Blocking ends the friendship on both sides, the blocked user only sees a removal.
     */
    @Test
    void blockEndsFriendship() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        befriend(alice, bob);
        try (TestSocket bobSocket = connect(bob); TestSocket aliceSocket = connect(alice)) {
            assertEquals(204, put("/v1/blocks/" + bob.id(), null, alice.accessToken()).statusCode());
            Map<?, ?> blocked = aliceSocket.awaitData("block.added");
            assertEquals(bob.id().toString(), ((Map<?, ?>) blocked.get("user")).get("id"));
            assertEquals(alice.id().toString(), bobSocket.awaitData("friend.removed").get("userId"));
            bobSocket.assertNone("block.added", Duration.ofMillis(300));
        }
        assertTrue(body(get("/v1/friends", alice.accessToken()), FriendList.class).friends().isEmpty());
        assertTrue(body(get("/v1/friends", bob.accessToken()), FriendList.class).friends().isEmpty());
        assertEquals(1, body(get("/v1/blocks", alice.accessToken()), BlockList.class).blocks().size());
        assertProblem(post("/v1/friends/requests", Map.of("userId", alice.id()), bob.accessToken()), 404, "not_found");

        assertEquals(204, delete("/v1/blocks/" + bob.id(), alice.accessToken()).statusCode());
        assertTrue(body(get("/v1/blocks", alice.accessToken()), BlockList.class).blocks().isEmpty());
        assertEquals(200, post("/v1/friends/requests", Map.of("userId", alice.id()), bob.accessToken()).statusCode());
    }

    /**
     * Declining, cancelling and removing.
     */
    @Test
    void declineCancelRemove() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        post("/v1/friends/requests", Map.of("userId", bob.id()), alice.accessToken());
        assertProblem(post("/v1/friends/requests/" + bob.id() + "/accept", null, alice.accessToken()),
                404, "not_found");
        assertEquals(204, post("/v1/friends/requests/" + alice.id() + "/decline", null, bob.accessToken())
                .statusCode());
        assertTrue(body(get("/v1/friends", alice.accessToken()), FriendList.class).requests().isEmpty());

        post("/v1/friends/requests", Map.of("userId", bob.id()), alice.accessToken());
        assertEquals(204, delete("/v1/friends/" + bob.id(), alice.accessToken()).statusCode());
        assertTrue(body(get("/v1/friends", bob.accessToken()), FriendList.class).requests().isEmpty());

        befriend(alice, bob);
        assertEquals(204, delete("/v1/friends/" + alice.id(), bob.accessToken()).statusCode());
        assertTrue(body(get("/v1/friends", alice.accessToken()), FriendList.class).friends().isEmpty());
        assertEquals(204, delete("/v1/friends/" + alice.id(), bob.accessToken()).statusCode());
    }

    /**
     * Hiding the online status makes the user appear offline to friends and tells them.
     */
    @Test
    void hiddenPresence() {
        TestUser alice = newUser(UserRole.USER);
        TestUser bob = newUser(UserRole.USER);
        befriend(alice, bob);
        try (TestSocket aliceSocket = connect(alice); TestSocket bobSocket = connect(bob)) {
            Map<?, ?> online = aliceSocket.awaitData("presence.updated");
            assertEquals(bob.id().toString(), online.get("userId"));
            assertEquals("online", ((Map<?, ?>) online.get("presence")).get("status"));

            patch("/v1/me/settings", Map.of("presenceVisibility", "nobody"), bob.accessToken());
            Map<?, ?> hidden = aliceSocket.awaitData("presence.updated");
            assertEquals("offline", ((Map<?, ?>) hidden.get("presence")).get("status"));
            FriendList list = body(get("/v1/friends", alice.accessToken()), FriendList.class);
            assertEquals(PresenceStatus.OFFLINE, list.friends().getFirst().presence().status());
            bobSocket.assertNone("presence.updated", Duration.ofMillis(100));
        }
    }
}
