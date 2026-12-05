package com.zyneonstudios.apex.connect.server.chat;

import java.time.Instant;
import java.util.UUID;

import com.zyneonstudios.apex.connect.protocol.chat.ConversationKind;

/**
 * A conversation joined with the membership of one user.
 *
 * @param id          id of the conversation
 * @param kind        kind of the conversation
 * @param lastSeq     {@code seq} of the newest message
 * @param lastReadSeq read position of the user
 * @param unreadCount unread messages of others that are not deleted
 * @param createdAt   time the conversation was created
 */
record ConversationRow(UUID id, ConversationKind kind, long lastSeq, long lastReadSeq, long unreadCount,
                       Instant createdAt) {
}
