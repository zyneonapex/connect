package com.zyneonstudios.apex.connect.server.presence;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

/**
 * Presence registry for a single server instance.
 */
@Component
class InMemoryPresenceRegistry implements PresenceRegistry {

    /**
     * Time a user stays online after the last connection closed.
     */
    static final Duration GRACE = Duration.ofSeconds(60);

    /**
     * State of an online user.
     *
     * @param connections  number of open connections
     * @param offlineSince time the last connection closed, or {@code null} while connected
     */
    private record State(int connections, Instant offlineSince) {
    }

    /**
     * Online users, including those in the grace period.
     */
    private final Map<UUID, State> states = new ConcurrentHashMap<>();

    /**
     * Creates the registry.
     */
    InMemoryPresenceRegistry() {
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean connectionOpened(UUID userId, Instant now) {
        boolean[] cameOnline = new boolean[1];
        states.compute(userId, (id, state) -> {
            cameOnline[0] = state == null;
            return new State(state == null ? 1 : state.connections() + 1, null);
        });
        return cameOnline[0];
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void connectionClosed(UUID userId, Instant now) {
        states.computeIfPresent(userId, (id, state) -> {
            int remaining = Math.max(0, state.connections() - 1);
            return new State(remaining, remaining == 0 ? now : null);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<UUID> expire(Instant now) {
        List<UUID> offline = new ArrayList<>();
        for (UUID userId : List.copyOf(states.keySet())) {
            states.computeIfPresent(userId, (id, state) -> {
                if (state.connections() == 0 && !state.offlineSince().plus(GRACE).isAfter(now)) {
                    offline.add(id);
                    return null;
                }
                return state;
            });
        }
        return offline;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isOnline(UUID userId) {
        return states.containsKey(userId);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void forget(UUID userId) {
        states.remove(userId);
    }
}
