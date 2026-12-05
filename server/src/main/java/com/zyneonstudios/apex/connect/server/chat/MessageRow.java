package com.zyneonstudios.apex.connect.server.chat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.zyneonstudios.apex.connect.protocol.attachment.Attachment;
import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.protocol.chat.MessageKind;

/**
 * A row of {@code messages}.
 *
 * @param id             id of the message
 * @param conversationId conversation of the message
 * @param seq            position within the conversation
 * @param senderId       sender, or {@code null}
 * @param kind           kind of the message
 * @param body           text, or {@code null}
 * @param clientNonce    nonce chosen by the sender, or {@code null}
 * @param replyTo        replied message, or {@code null}
 * @param createdAt      time the message was sent
 * @param editedAt       time of the last edit, or {@code null}
 * @param deletedAt      time of deletion, or {@code null}
 */
public record MessageRow(UUID id, UUID conversationId, long seq, UUID senderId, MessageKind kind, String body,
                         UUID clientNonce, UUID replyTo, Instant createdAt, Instant editedAt, Instant deletedAt) {

    /**
     * Converts the row for a viewer. The client nonce is only visible to the sender; a deleted
     * message has no attachments.
     *
     * @param viewerId    the user who receives the message, or {@code null}
     * @param attachments the message's attachments
     * @return the message
     */
    Message toMessage(UUID viewerId, List<Attachment> attachments) {
        return new Message(id, conversationId, seq, senderId, kind, body,
                viewerId != null && viewerId.equals(senderId) ? clientNonce : null,
                replyTo, createdAt, editedAt, deletedAt, deletedAt == null ? attachments : List.of());
    }
}
