package com.zyneonstudios.apex.connect.protocol.realtime;

import java.util.Map;

import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.protocol.chat.ReadState;
import com.zyneonstudios.apex.connect.protocol.chat.Typing;
import com.zyneonstudios.apex.connect.protocol.chat.TypingRequest;
import com.zyneonstudios.apex.connect.protocol.presence.PresenceUpdate;
import com.zyneonstudios.apex.connect.protocol.social.BlockedUser;
import com.zyneonstudios.apex.connect.protocol.social.Friend;
import com.zyneonstudios.apex.connect.protocol.social.FriendRequest;
import com.zyneonstudios.apex.connect.protocol.user.UserRef;

/**
 * Type names of the WebSocket protocol and the classes of their {@code data}.
 * <p>
 * Server events are sent to every connection of the affected users, including the other devices of
 * the user who caused them, so all devices stay in sync. Clients deduplicate by envelope id and
 * treat events as hints: REST stays the source of truth.
 */
public final class EventTypes {

    /**
     * Server: sent once after connecting. Data: {@link Hello}.
     */
    public static final String HELLO = "hello";

    /**
     * Server: answer to {@link #AUTH_RENEW}. Data: {@link AuthRenewed}.
     */
    public static final String AUTH_RENEWED = "auth.renewed";

    /**
     * Server: the access token expires soon. Data: {@link SessionExpiring}.
     */
    public static final String SESSION_EXPIRING = "session.expiring";

    /**
     * Server: the session was ended, the connection is closed next. Data: {@link SessionRevoked}.
     */
    public static final String SESSION_REVOKED = "session.revoked";

    /**
     * Server: a client operation failed. Data: {@link OperationError}.
     */
    public static final String ERROR = "error";

    /**
     * Server: a friend request between the user and someone else was created; the direction tells
     * who sent it. Data: {@link FriendRequest}.
     */
    public static final String FRIEND_REQUEST_CREATED = "friend.request.created";

    /**
     * Server: a pending request was declined or cancelled. Data: {@link UserRef} of the other user.
     */
    public static final String FRIEND_REQUEST_REMOVED = "friend.request.removed";

    /**
     * Server: a friend request was accepted. Data: {@link Friend}.
     */
    public static final String FRIEND_ADDED = "friend.added";

    /**
     * Server: a friendship ended. Data: {@link UserRef} of the former friend.
     */
    public static final String FRIEND_REMOVED = "friend.removed";

    /**
     * Server, only to the blocking user's devices: a user was blocked. Data: {@link BlockedUser}.
     */
    public static final String BLOCK_ADDED = "block.added";

    /**
     * Server, only to the blocking user's devices: a block was lifted. Data: {@link UserRef}.
     */
    public static final String BLOCK_REMOVED = "block.removed";

    /**
     * Server: a friend's presence changed. Data: {@link PresenceUpdate}.
     */
    public static final String PRESENCE_UPDATED = "presence.updated";

    /**
     * Server: a new message. Data: {@link Message}.
     */
    public static final String MESSAGE_CREATED = "message.created";

    /**
     * Server: a message was edited. Data: {@link Message}.
     */
    public static final String MESSAGE_UPDATED = "message.updated";

    /**
     * Server: a message was deleted. Data: the tombstone as {@link Message}.
     */
    public static final String MESSAGE_DELETED = "message.deleted";

    /**
     * Server: a member's read position changed. Data: {@link ReadState}.
     */
    public static final String CONVERSATION_READ = "conversation.read";

    /**
     * Server: another member is typing. Data: {@link Typing}. Client: the user is typing. Data:
     * {@link TypingRequest}.
     */
    public static final String TYPING = "typing";

    /**
     * Client: renews the access token of the connection. Data: {@link AuthRenew}.
     */
    public static final String AUTH_RENEW = "auth.renew";

    /**
     * Server events and their data classes.
     */
    private static final Map<String, Class<?>> SERVER_EVENTS = Map.ofEntries(
            Map.entry(HELLO, Hello.class),
            Map.entry(AUTH_RENEWED, AuthRenewed.class),
            Map.entry(SESSION_EXPIRING, SessionExpiring.class),
            Map.entry(SESSION_REVOKED, SessionRevoked.class),
            Map.entry(ERROR, OperationError.class),
            Map.entry(FRIEND_REQUEST_CREATED, FriendRequest.class),
            Map.entry(FRIEND_REQUEST_REMOVED, UserRef.class),
            Map.entry(FRIEND_ADDED, Friend.class),
            Map.entry(FRIEND_REMOVED, UserRef.class),
            Map.entry(BLOCK_ADDED, BlockedUser.class),
            Map.entry(BLOCK_REMOVED, UserRef.class),
            Map.entry(PRESENCE_UPDATED, PresenceUpdate.class),
            Map.entry(MESSAGE_CREATED, Message.class),
            Map.entry(MESSAGE_UPDATED, Message.class),
            Map.entry(MESSAGE_DELETED, Message.class),
            Map.entry(CONVERSATION_READ, ReadState.class),
            Map.entry(TYPING, Typing.class));

    /**
     * Prevents instantiation of this constants class.
     */
    private EventTypes() {
    }

    /**
     * Returns the data class of a server event.
     *
     * @param type the event type
     * @return the class of the event's {@code data}, or {@code null} for unknown types, which the
     *         client ignores
     */
    public static Class<?> dataType(String type) {
        return type == null ? null : SERVER_EVENTS.get(type);
    }
}
