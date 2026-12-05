package com.zyneonstudios.apex.connect.protocol.user;

import java.util.UUID;

/**
 * Reference to a user by id, used by events that only name a user.
 *
 * @param userId Minecraft UUID of the user
 */
public record UserRef(UUID userId) {
}
