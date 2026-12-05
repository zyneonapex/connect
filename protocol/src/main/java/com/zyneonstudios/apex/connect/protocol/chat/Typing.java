package com.zyneonstudios.apex.connect.protocol.chat;

import java.util.UUID;

/**
 * Data of the {@code typing} event: another member is typing. Clients show the indicator for
 * a few seconds unless the event is repeated.
 *
 * @param conversationId the conversation
 * @param userId         the member who is typing
 */
public record Typing(UUID conversationId, UUID userId) {
}
