package com.zyneonstudios.apex.connect.protocol.user;

import java.util.UUID;

/**
 * Public profile of an Apex Connect user.
 *
 * @param id   Minecraft UUID of the user
 * @param name current Minecraft name of the user
 * @param role role of the user
 */
public record UserProfile(UUID id, String name, UserRole role) {
}
