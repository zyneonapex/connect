package com.zyneonstudios.apex.connect.server.realtime;

import java.util.Collection;
import java.util.UUID;

/**
 * Delivers server events to the open connections of users.
 * <p>
 * Delivery is best effort: users without a connection simply miss the event and resync through
 * REST. Callers publish after their transaction committed.
 */
public interface EventBus {

    /**
     * Sends an event to all connections of a user.
     *
     * @param userId receiver
     * @param type   event type, see {@link com.zyneonstudios.apex.connect.protocol.realtime.EventTypes}
     * @param data   event data
     */
    void publish(UUID userId, String type, Object data);

    /**
     * Sends the same event to all connections of several users.
     *
     * @param userIds receivers
     * @param type    event type
     * @param data    event data
     */
    default void publish(Collection<UUID> userIds, String type, Object data) {
        for (UUID userId : userIds) {
            publish(userId, type, data);
        }
    }
}
