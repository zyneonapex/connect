package com.zyneonstudios.apex.connect.server.chat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.zyneonstudios.apex.connect.protocol.attachment.Attachment;
import com.zyneonstudios.apex.connect.protocol.chat.Message;
import com.zyneonstudios.apex.connect.server.attachment.AttachmentRepository;

/**
 * Turns message rows into the messages a viewer sees, including their attachments.
 */
@Component
public class MessageViews {

    /**
     * Database access for attachments.
     */
    private final AttachmentRepository attachments;

    /**
     * Creates the component.
     *
     * @param attachments database access for attachments
     */
    MessageViews(AttachmentRepository attachments) {
        this.attachments = attachments;
    }

    /**
     * Converts one message.
     *
     * @param row      the message
     * @param viewerId the viewer, or {@code null} to hide the client nonce
     * @return the message
     */
    public Message view(MessageRow row, UUID viewerId) {
        return view(List.of(row), viewerId).getFirst();
    }

    /**
     * Converts several messages with one attachment query.
     *
     * @param rows     the messages
     * @param viewerId the viewer, or {@code null} to hide client nonces
     * @return the messages in the same order
     */
    public List<Message> view(List<MessageRow> rows, UUID viewerId) {
        Map<UUID, List<Attachment>> byMessage = attachments.byMessages(rows.stream().map(MessageRow::id).toList());
        return rows.stream().map(row -> row.toMessage(viewerId, byMessage.getOrDefault(row.id(), List.of()))).toList();
    }
}
