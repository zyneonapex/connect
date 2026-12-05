package com.zyneonstudios.apex.connect.protocol.chat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.zyneonstudios.apex.connect.protocol.attachment.Attachment;

/**
 * A message. Also the data of the {@code message.created}, {@code message.updated} and
 * {@code message.deleted} events.
 * <p>
 * A deleted message is a tombstone: {@code body} is {@code null} and {@code deletedAt} is set,
 * {@code seq} stays.
 *
 * @param id             id of the message
 * @param conversationId conversation of the message
 * @param seq            gapless, strictly increasing position within the conversation
 * @param senderId       Minecraft UUID of the sender, {@code null} for system messages and deleted accounts
 * @param kind           kind of the message
 * @param body           text, at most 4000 characters, {@code null} if deleted
 * @param clientNonce    nonce the sender sent with the message, only visible to the sender
 * @param replyTo        id of the message this one replies to, or {@code null}
 * @param createdAt      time the message was sent
 * @param editedAt       time of the last edit, or {@code null}
 * @param deletedAt      time of deletion, or {@code null}
 * @param attachments    attached files, empty if there are none or the message was deleted
 */
public record Message(
        UUID id,
        UUID conversationId,
        long seq,
        UUID senderId,
        MessageKind kind,
        String body,
        UUID clientNonce,
        UUID replyTo,
        Instant createdAt,
        Instant editedAt,
        Instant deletedAt,
        List<Attachment> attachments) {
}
