package com.zyneonstudios.apex.connect.server.realtime;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * The open connections of this server instance, by user.
 */
@Component
class ConnectionRegistry {

    /**
     * Open connections by user.
     */
    private final Map<UUID, Set<Connection>> byUser = new ConcurrentHashMap<>();

    /**
     * Creates the registry.
     */
    ConnectionRegistry() {
    }

    /**
     * Adds a connection unless the user already has the maximum number of connections.
     *
     * @param connection the new connection
     * @return {@code true} if added, {@code false} if the limit was reached
     */
    boolean add(Connection connection) {
        boolean[] added = new boolean[1];
        byUser.compute(connection.userId(), (userId, connections) -> {
            Set<Connection> set = connections == null ? ConcurrentHashMap.newKeySet() : connections;
            if (set.size() < RealtimeLimits.MAX_CONNECTIONS_PER_USER) {
                added[0] = set.add(connection);
            }
            return set.isEmpty() ? null : set;
        });
        return added[0];
    }

    /**
     * Removes a connection.
     *
     * @param connection the closed connection
     * @return {@code true} if the connection was registered
     */
    boolean remove(Connection connection) {
        boolean[] removed = new boolean[1];
        byUser.computeIfPresent(connection.userId(), (userId, connections) -> {
            removed[0] = connections.remove(connection);
            return connections.isEmpty() ? null : connections;
        });
        return removed[0];
    }

    /**
     * Returns the connections of a user.
     *
     * @param userId the user
     * @return a snapshot of the user's connections
     */
    List<Connection> ofUser(UUID userId) {
        Set<Connection> connections = byUser.get(userId);
        return connections == null ? List.of() : List.copyOf(connections);
    }

    /**
     * Returns all connections.
     *
     * @return a snapshot of all connections
     */
    List<Connection> all() {
        List<Connection> all = new ArrayList<>();
        byUser.values().forEach(all::addAll);
        return all;
    }
}
