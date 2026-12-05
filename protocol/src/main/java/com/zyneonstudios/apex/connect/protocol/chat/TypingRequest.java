package com.zyneonstudios.apex.connect.protocol.chat;

import java.util.UUID;

/**
 * Data of the client operation {@code typing}: the user is typing in a conversation. Clients
 * send it at most every few seconds while the user types.
 *
 * @param conversationId the conversation
 */
public record TypingRequest(UUID conversationId) {
}
