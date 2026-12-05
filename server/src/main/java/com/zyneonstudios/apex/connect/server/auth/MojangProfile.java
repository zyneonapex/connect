package com.zyneonstudios.apex.connect.server.auth;

import java.util.UUID;

/**
 * A Minecraft profile confirmed by the Mojang session server.
 *
 * @param id   Minecraft UUID
 * @param name Minecraft name with correct capitalization
 */
public record MojangProfile(UUID id, String name) {
}
