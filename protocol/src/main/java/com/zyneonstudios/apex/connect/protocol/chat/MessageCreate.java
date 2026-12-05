package com.zyneonstudios.apex.connect.protocol.chat;

import java.util.List;
import java.util.UUID;

/**
 * Sends a message ({@code POST /v1/conversations/{id}/messages}).
 *
 * @param clientNonce   random id chosen by the client; sending again with the same nonce returns the
 *                      stored message instead of creating a second one
 * @param body          text, at most 4000 characters; may be empty if attachments are sent
 * @param replyTo       id of a message in the same conversation, or {@code null}
 * @param attachmentIds ids of own, ready attachments uploaded to the same conversation and not yet
 *                      attached to a message, at most
 *                      {@value com.zyneonstudios.apex.connect.protocol.attachment.AttachmentHeaders#MAX_PER_MESSAGE};
 *                      may be {@code null}
 */
public record MessageCreate(UUID clientNonce, String body, UUID replyTo, List<UUID> attachmentIds) {

    /**
     * Creates a text message without attachments.
     *
     * @param clientNonce random id chosen by the client
     * @param body        text, 1 to 4000 characters
     * @param replyTo     id of a message in the same conversation, or {@code null}
     */
    public MessageCreate(UUID clientNonce, String body, UUID replyTo) {
        this(clientNonce, body, replyTo, null);
    }
}
