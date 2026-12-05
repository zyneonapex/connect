package com.zyneonstudios.apex.connect.protocol.chat;

import java.util.UUID;

/**
 * Data of the {@code conversation.read} event: a member read up to a position.
 *
 * @param conversationId the conversation
 * @param userId         the member
 * @param lastReadSeq    the member's new read position
 */
public record ReadState(UUID conversationId, UUID userId, long lastReadSeq) {
}
