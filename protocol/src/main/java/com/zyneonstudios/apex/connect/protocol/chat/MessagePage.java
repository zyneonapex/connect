package com.zyneonstudios.apex.connect.protocol.chat;

import java.util.List;

/**
 * A page of messages in ascending {@code seq} order.
 *
 * @param messages the messages, oldest first
 * @param hasMore  whether more messages exist in the requested direction
 */
public record MessagePage(List<Message> messages, boolean hasMore) {
}
