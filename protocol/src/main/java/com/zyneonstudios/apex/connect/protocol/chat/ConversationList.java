package com.zyneonstudios.apex.connect.protocol.chat;

import java.util.List;

/**
 * Conversations of the signed-in user, most recently active first.
 *
 * @param conversations the conversations
 */
public record ConversationList(List<Conversation> conversations) {
}
