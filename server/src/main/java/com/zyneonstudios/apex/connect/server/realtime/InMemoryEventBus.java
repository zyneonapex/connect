package com.zyneonstudios.apex.connect.server.realtime;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

/**
 * Event bus for a single server instance: delivers events directly to the local connections.
 */
@Component
class InMemoryEventBus implements EventBus {

    /**
     * Open connections.
     */
    private final ConnectionRegistry connections;

    /**
     * Serializes events.
     */
    private final Frames frames;

    /**
     * Creates the event bus.
     *
     * @param connections open connections
     * @param frames      serializes events
     */
    InMemoryEventBus(ConnectionRegistry connections, Frames frames) {
        this.connections = connections;
        this.frames = frames;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void publish(UUID userId, String type, Object data) {
        List<Connection> targets = connections.ofUser(userId);
        if (targets.isEmpty()) {
            return;
        }
        String frame = frames.event(type, null, data);
        for (Connection connection : targets) {
            connection.send(frame);
        }
    }
}
