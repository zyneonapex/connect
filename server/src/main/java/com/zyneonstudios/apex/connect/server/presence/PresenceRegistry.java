package com.zyneonstudios.apex.connect.server.presence;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Tracks which users are online. A user stays online for a grace period after the last connection
 * closed, so short reconnects do not produce offline/online flapping.
 */
public interface PresenceRegistry {

    /**
     * Records an opened connection.
     *
     * @param userId the user
     * @param now    current time
     * @return {@code true} if the user was offline before and is online now
     */
    boolean connectionOpened(UUID userId, Instant now);

    /**
     * Records a closed connection. When it was the user's last one, the grace period starts.
     *
     * @param userId the user
     * @param now    current time
     */
    void connectionClosed(UUID userId, Instant now);

    /**
     * Marks users offline whose grace period ended.
     *
     * @param now current time
     * @return the users that went offline
     */
    List<UUID> expire(Instant now);

    /**
     * Checks whether a user is online, including the grace period.
     *
     * @param userId the user
     * @return {@code true} if online
     */
    boolean isOnline(UUID userId);

    /**
     * Forgets a user immediately, for example after account deletion.
     *
     * @param userId the user
     */
    void forget(UUID userId);
}
