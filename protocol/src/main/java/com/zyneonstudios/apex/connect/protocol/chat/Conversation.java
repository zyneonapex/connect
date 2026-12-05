package com.zyneonstudios.apex.connect.protocol.chat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * A conversation of the signed-in user.
 *
 * @param id          id of the conversation
 * @param kind        kind of the conversation
 * @param members     all current members including the signed-in user; a direct conversation whose
 *                    other member deleted the account has only one member
 * @param lastSeq     {@code seq} of the newest message, 0 if there is none
 * @param lastReadSeq highest {@code seq} the signed-in user has read
 * @param unreadCount number of messages from others after {@code lastReadSeq} that are not deleted
 * @param lastMessage newest message, or {@code null}
 * @param canSend     whether the signed-in user may currently send messages (direct conversations: only
 *                    between friends)
 * @param createdAt   time the conversation was created
 */
public record Conversation(
        UUID id,
        ConversationKind kind,
        List<ConversationMember> members,
        long lastSeq,
        long lastReadSeq,
        long unreadCount,
        Message lastMessage,
        boolean canSend,
        Instant createdAt) {
}
