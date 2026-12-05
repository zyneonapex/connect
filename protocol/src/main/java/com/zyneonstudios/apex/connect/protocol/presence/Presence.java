package com.zyneonstudios.apex.connect.protocol.presence;

/**
 * Presence of a user as seen by a friend.
 *
 * @param status online status
 */
public record Presence(PresenceStatus status) {
}
