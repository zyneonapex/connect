package com.zyneonstudios.apex.connect.protocol.presence;

import java.util.UUID;

/**
 * Data of the {@code presence.updated} event: the presence of a friend changed.
 *
 * @param userId   Minecraft UUID of the friend
 * @param presence the new presence
 */
public record PresenceUpdate(UUID userId, Presence presence) {
}
