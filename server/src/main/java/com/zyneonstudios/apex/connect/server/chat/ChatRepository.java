package com.zyneonstudios.apex.connect.server.chat;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.protocol.chat.ConversationKind;
import com.zyneonstudios.apex.connect.protocol.chat.MessageKind;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.db.SqlTime;

/**
 * Database access for conversations, members and messages. Read methods for messages are public
 * because reports and the data export use them.
 */
@Repository
public class ChatRepository {

    /**
     * Columns of {@code messages}.
     */
    private static final String MESSAGE_COLUMNS = """
            id, conversation_id, seq, sender_id, kind, body, client_nonce, reply_to, created_at, edited_at,
            deleted_at""";

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC client for the Apex database
     */
    ChatRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Creates the direct conversation of two users, or returns the existing one.
     *
     * @param directKey unique key of the pair
     * @param a         one user
     * @param b         the other user
     * @param now       time of creation
     * @return id of the conversation
     */
    UUID createDirect(String directKey, UUID a, UUID b, Instant now) {
        Optional<UUID> created = jdbc.sql("""
                        INSERT INTO conversations (kind, direct_key, created_at) VALUES ('direct', :key, :now)
                        ON CONFLICT (direct_key) DO NOTHING
                        RETURNING id
                        """)
                .param("key", directKey)
                .param("now", SqlTime.toSql(now))
                .query(UUID.class)
                .optional();
        if (created.isEmpty()) {
            return findDirect(directKey).orElseThrow();
        }
        for (UUID member : List.of(a, b)) {
            jdbc.sql("""
                            INSERT INTO conversation_members (conversation_id, user_id, joined_at)
                            VALUES (:conversation, :user, :now)
                            ON CONFLICT DO NOTHING
                            """)
                    .param("conversation", created.get())
                    .param("user", member)
                    .param("now", SqlTime.toSql(now))
                    .update();
        }
        return created.get();
    }

    /**
     * Finds the direct conversation of a pair.
     *
     * @param directKey unique key of the pair
     * @return id of the conversation, or empty if there is none
     */
    Optional<UUID> findDirect(String directKey) {
        return jdbc.sql("SELECT id FROM conversations WHERE direct_key = :key")
                .param("key", directKey)
                .query(UUID.class)
                .optional();
    }

    /**
     * Lists the conversations of a user with read state and unread count.
     *
     * @param userId the user
     * @param id     only this conversation, or {@code null} for all
     * @return the conversations, most recently active first
     */
    List<ConversationRow> conversationsOf(UUID userId, UUID id) {
        return jdbc.sql("""
                        SELECT c.id, c.kind, c.last_seq, c.created_at, cm.last_read_seq,
                               (SELECT count(*) FROM messages m
                                 WHERE m.conversation_id = c.id AND m.seq > cm.last_read_seq
                                   AND m.deleted_at IS NULL AND m.sender_id IS DISTINCT FROM :user) AS unread
                        FROM conversation_members cm
                        JOIN conversations c ON c.id = cm.conversation_id
                        WHERE cm.user_id = :user AND (CAST(:id AS uuid) IS NULL OR c.id = CAST(:id AS uuid))
                        ORDER BY COALESCE((SELECT m.created_at FROM messages m
                                            WHERE m.conversation_id = c.id AND m.seq = c.last_seq),
                                          c.created_at) DESC
                        LIMIT 1000
                        """)
                .param("user", userId)
                .param("id", id)
                .query((rs, rowNum) -> new ConversationRow(
                        rs.getObject("id", UUID.class),
                        ConversationKind.fromCode(rs.getString("kind")),
                        rs.getLong("last_seq"),
                        rs.getLong("last_read_seq"),
                        rs.getLong("unread"),
                        SqlTime.read(rs, "created_at")))
                .list();
    }

    /**
     * Loads the members of several conversations with their profiles.
     *
     * @param conversationIds the conversations
     * @return the members, grouped by conversation
     */
    Map<UUID, List<MemberRow>> members(Collection<UUID> conversationIds) {
        if (conversationIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql("""
                        SELECT cm.conversation_id, cm.last_read_seq, u.id, u.name, u.role
                        FROM conversation_members cm JOIN users u ON u.id = cm.user_id
                        WHERE cm.conversation_id = ANY(:ids)
                        ORDER BY lower(u.name)
                        """)
                .param("ids", conversationIds.toArray(UUID[]::new))
                .query((rs, rowNum) -> new MemberRow(
                        rs.getObject("conversation_id", UUID.class),
                        new UserProfile(rs.getObject("id", UUID.class), rs.getString("name"),
                                UserRole.fromCode(rs.getString("role"))),
                        rs.getLong("last_read_seq")))
                .list()
                .stream()
                .collect(Collectors.groupingBy(MemberRow::conversationId));
    }

    /**
     * Lists the member ids of a conversation.
     *
     * @param conversationId the conversation
     * @return the members
     */
    public List<UUID> memberIds(UUID conversationId) {
        return jdbc.sql("SELECT user_id FROM conversation_members WHERE conversation_id = :id")
                .param("id", conversationId)
                .query(UUID.class)
                .list();
    }

    /**
     * Returns the kind of a conversation.
     *
     * @param conversationId the conversation
     * @return the kind, or empty if the conversation does not exist
     */
    Optional<ConversationKind> kind(UUID conversationId) {
        return jdbc.sql("SELECT kind FROM conversations WHERE id = :id")
                .param("id", conversationId)
                .query((rs, rowNum) -> ConversationKind.fromCode(rs.getString("kind")))
                .optional();
    }

    /**
     * Loads the newest message of several conversations.
     *
     * @param conversationIds the conversations
     * @return the newest messages by conversation
     */
    Map<UUID, MessageRow> lastMessages(Collection<UUID> conversationIds) {
        if (conversationIds.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql("SELECT " + prefixed("m") + """
                         FROM conversations c JOIN messages m ON m.conversation_id = c.id AND m.seq = c.last_seq
                        WHERE c.id = ANY(:ids)
                        """)
                .param("ids", conversationIds.toArray(UUID[]::new))
                .query(ChatRepository::mapMessage)
                .list()
                .stream()
                .collect(Collectors.toMap(MessageRow::conversationId, Function.identity()));
    }

    /**
     * Locks a conversation for appending a message.
     *
     * @param conversationId the conversation
     * @return the current {@code last_seq}
     */
    long lockForAppend(UUID conversationId) {
        return jdbc.sql("SELECT last_seq FROM conversations WHERE id = :id FOR UPDATE")
                .param("id", conversationId)
                .query(Long.class)
                .single();
    }

    /**
     * Finds a message by sender and client nonce.
     *
     * @param senderId the sender
     * @param nonce    the client nonce
     * @return the message, or empty if there is none
     */
    Optional<MessageRow> findByNonce(UUID senderId, UUID nonce) {
        return jdbc.sql("SELECT " + MESSAGE_COLUMNS + " FROM messages WHERE sender_id = :sender AND client_nonce = :nonce")
                .param("sender", senderId)
                .param("nonce", nonce)
                .query(ChatRepository::mapMessage)
                .optional();
    }

    /**
     * Appends a message. The conversation must be locked with {@link #lockForAppend}.
     *
     * @param conversationId the conversation
     * @param seq            the new {@code seq}, {@code last_seq + 1}
     * @param senderId       the sender
     * @param kind           kind of the message
     * @param body           text
     * @param nonce          client nonce
     * @param replyTo        replied message, or {@code null}
     * @param now            time of sending
     * @return the stored message
     */
    MessageRow append(UUID conversationId, long seq, UUID senderId, MessageKind kind, String body, UUID nonce,
                      UUID replyTo, Instant now) {
        jdbc.sql("UPDATE conversations SET last_seq = :seq WHERE id = :id")
                .param("id", conversationId)
                .param("seq", seq)
                .update();
        jdbc.sql("""
                        UPDATE conversation_members SET last_read_seq = :seq
                        WHERE conversation_id = :id AND user_id = :sender
                        """)
                .param("id", conversationId)
                .param("sender", senderId)
                .param("seq", seq)
                .update();
        return jdbc.sql("""
                        INSERT INTO messages (conversation_id, seq, sender_id, kind, body, client_nonce, reply_to, created_at)
                        VALUES (:conversation, :seq, :sender, :kind, :body, :nonce, :replyTo, :now)
                        RETURNING
                        """ + MESSAGE_COLUMNS)
                .param("conversation", conversationId)
                .param("seq", seq)
                .param("sender", senderId)
                .param("kind", kind.code())
                .param("body", body)
                .param("nonce", nonce)
                .param("replyTo", replyTo)
                .param("now", SqlTime.toSql(now))
                .query(ChatRepository::mapMessage)
                .single();
    }

    /**
     * Finds a message.
     *
     * @param messageId id of the message
     * @return the message, or empty if there is none
     */
    public Optional<MessageRow> findMessage(UUID messageId) {
        return jdbc.sql("SELECT " + MESSAGE_COLUMNS + " FROM messages WHERE id = :id")
                .param("id", messageId)
                .query(ChatRepository::mapMessage)
                .optional();
    }

    /**
     * Loads messages of a conversation by id.
     *
     * @param conversationId the conversation
     * @param messageIds     ids of the messages
     * @return the messages that belong to the conversation, oldest first
     */
    public List<MessageRow> findMessages(UUID conversationId, Collection<UUID> messageIds) {
        if (messageIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("SELECT " + MESSAGE_COLUMNS
                        + " FROM messages WHERE conversation_id = :conversation AND id = ANY(:ids) ORDER BY seq")
                .param("conversation", conversationId)
                .param("ids", messageIds.toArray(UUID[]::new))
                .query(ChatRepository::mapMessage)
                .list();
    }

    /**
     * Loads messages after a position.
     *
     * @param conversationId the conversation
     * @param afterSeq       exclusive lower bound
     * @param limit          maximum number of messages
     * @return the messages, oldest first
     */
    List<MessageRow> after(UUID conversationId, long afterSeq, int limit) {
        return jdbc.sql("SELECT " + MESSAGE_COLUMNS + """
                         FROM messages WHERE conversation_id = :conversation AND seq > :seq
                        ORDER BY seq ASC LIMIT :limit
                        """)
                .param("conversation", conversationId)
                .param("seq", afterSeq)
                .param("limit", limit)
                .query(ChatRepository::mapMessage)
                .list();
    }

    /**
     * Loads messages before a position, or the newest ones.
     *
     * @param conversationId the conversation
     * @param beforeSeq      exclusive upper bound, or {@link Long#MAX_VALUE} for the newest messages
     * @param limit          maximum number of messages
     * @return the messages, newest first
     */
    public List<MessageRow> before(UUID conversationId, long beforeSeq, int limit) {
        return jdbc.sql("SELECT " + MESSAGE_COLUMNS + """
                         FROM messages WHERE conversation_id = :conversation AND seq < :seq
                        ORDER BY seq DESC LIMIT :limit
                        """)
                .param("conversation", conversationId)
                .param("seq", beforeSeq)
                .param("limit", limit)
                .query(ChatRepository::mapMessage)
                .list();
    }

    /**
     * Replaces the text of an own message that is not deleted.
     *
     * @param messageId id of the message
     * @param senderId  the sender
     * @param body      new text
     * @param now       time of the edit
     * @return the edited message, or empty if it is not the sender's or deleted
     */
    Optional<MessageRow> edit(UUID messageId, UUID senderId, String body, Instant now) {
        return jdbc.sql("UPDATE messages SET body = :body, edited_at = :now "
                        + "WHERE id = :id AND sender_id = :sender AND deleted_at IS NULL AND kind = 'text' RETURNING "
                        + MESSAGE_COLUMNS)
                .param("id", messageId)
                .param("sender", senderId)
                .param("body", body)
                .param("now", SqlTime.toSql(now))
                .query(ChatRepository::mapMessage)
                .optional();
    }

    /**
     * Turns an own message into a tombstone.
     *
     * @param messageId id of the message
     * @param senderId  the sender
     * @param now       time of deletion
     * @return the tombstone, or empty if it is not the sender's or already deleted
     */
    Optional<MessageRow> tombstone(UUID messageId, UUID senderId, Instant now) {
        return jdbc.sql("UPDATE messages SET body = NULL, payload = NULL, deleted_at = :now "
                        + "WHERE id = :id AND sender_id = :sender AND deleted_at IS NULL RETURNING " + MESSAGE_COLUMNS)
                .param("id", messageId)
                .param("sender", senderId)
                .param("now", SqlTime.toSql(now))
                .query(ChatRepository::mapMessage)
                .optional();
    }

    /**
     * Moves a member's read position forward, never beyond the newest message.
     *
     * @param conversationId the conversation
     * @param userId         the member
     * @param seq            the requested position
     * @return the previous and the new read position, or empty if the user is not a member
     */
    Optional<long[]> markRead(UUID conversationId, UUID userId, long seq) {
        return jdbc.sql("""
                        UPDATE conversation_members cm
                        SET last_read_seq = GREATEST(cm.last_read_seq, LEAST(:seq, c.last_seq))
                        FROM conversations c, (SELECT last_read_seq FROM conversation_members
                                               WHERE conversation_id = :conversation AND user_id = :user) old
                        WHERE c.id = cm.conversation_id AND cm.conversation_id = :conversation AND cm.user_id = :user
                        RETURNING old.last_read_seq AS previous, cm.last_read_seq AS current
                        """)
                .param("conversation", conversationId)
                .param("user", userId)
                .param("seq", seq)
                .query((rs, rowNum) -> new long[] {rs.getLong("previous"), rs.getLong("current")})
                .optional();
    }

    /**
     * Detaches the direct conversations of a user from their pair key before the account is
     * deleted. The other members keep the history, and a new account with the same Minecraft UUID
     * gets a new conversation instead of the old one.
     *
     * @param userId the user whose account is deleted
     */
    void retireDirectConversations(UUID userId) {
        jdbc.sql("""
                        UPDATE conversations SET direct_key = 'deleted:' || id
                        WHERE kind = 'direct'
                          AND id IN (SELECT conversation_id FROM conversation_members WHERE user_id = :user)
                        """)
                .param("user", userId)
                .update();
    }

    /**
     * Lists all messages a user sent, for the data export.
     *
     * @param senderId the sender
     * @return the messages, oldest first
     */
    public List<MessageRow> sentBy(UUID senderId) {
        return jdbc.sql("SELECT " + MESSAGE_COLUMNS + " FROM messages WHERE sender_id = :sender ORDER BY created_at")
                .param("sender", senderId)
                .query(ChatRepository::mapMessage)
                .list();
    }

    /**
     * Returns the message columns with a table alias.
     *
     * @param alias the table alias
     * @return the prefixed column list
     */
    private static String prefixed(String alias) {
        return MESSAGE_COLUMNS.lines()
                .flatMap(line -> Arrays.stream(line.split(",")))
                .map(String::strip)
                .filter(column -> !column.isEmpty())
                .map(column -> alias + "." + column)
                .collect(Collectors.joining(", "));
    }

    /**
     * Maps a row of {@code messages}.
     *
     * @param rs     result set positioned on a row
     * @param rowNum number of the row
     * @return the message
     * @throws SQLException if a column cannot be read
     */
    static MessageRow mapMessage(ResultSet rs, int rowNum) throws SQLException {
        return new MessageRow(
                rs.getObject("id", UUID.class),
                rs.getObject("conversation_id", UUID.class),
                rs.getLong("seq"),
                rs.getObject("sender_id", UUID.class),
                MessageKind.fromCode(rs.getString("kind")),
                rs.getString("body"),
                rs.getObject("client_nonce", UUID.class),
                rs.getObject("reply_to", UUID.class),
                SqlTime.read(rs, "created_at"),
                SqlTime.read(rs, "edited_at"),
                SqlTime.read(rs, "deleted_at"));
    }
}
