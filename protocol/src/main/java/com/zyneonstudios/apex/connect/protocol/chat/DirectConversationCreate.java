package com.zyneonstudios.apex.connect.protocol.chat;

import java.util.UUID;

/**
 * Opens the direct conversation with a friend ({@code POST /v1/conversations/direct}). An
 * existing conversation is returned instead of creating a second one.
 *
 * @param userId Minecraft UUID of the friend
 */
public record DirectConversationCreate(UUID userId) {
}
