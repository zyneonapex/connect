package com.zyneonstudios.apex.connect.protocol.chat;

/**
 * Marks messages as read ({@code POST /v1/conversations/{id}/read}). The read position never
 * moves backwards.
 *
 * @param seq highest {@code seq} the user has read
 */
public record ReadUpdate(long seq) {
}
