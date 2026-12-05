package com.zyneonstudios.apex.connect.protocol.social;

import java.util.UUID;

/**
 * Sends a friend request ({@code POST /v1/friends/requests}). Exactly one of the two fields
 * must be set.
 *
 * @param userId Minecraft UUID of the receiver, or {@code null}
 * @param name   Minecraft name of the receiver, case-insensitive, or {@code null}
 */
public record FriendRequestCreate(UUID userId, String name) {
}
