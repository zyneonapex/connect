package com.zyneonstudios.apex.connect.protocol.chat;

/**
 * Edits the text of an own message ({@code PATCH /v1/messages/{id}}).
 *
 * @param body new text, 1 to 4000 characters
 */
public record MessageUpdate(String body) {
}
