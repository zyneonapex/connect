package com.zyneonstudios.apex.connect.server.realtime;

import java.util.UUID;

/**
 * Is told when connections open and close, for example to track presence.
 */
public interface ConnectionListener {

    /**
     * Called after a connection of a user was opened.
     *
     * @param userId the user
     */
    void connectionOpened(UUID userId);

    /**
     * Called after a connection of a user was closed.
     *
     * @param userId the user
     */
    void connectionClosed(UUID userId);
}
