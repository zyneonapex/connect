package com.zyneonstudios.apex.connect.server.presence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/**
 * Tests of the presence grace period.
 */
class InMemoryPresenceRegistryTest {

    /**
     * Creates the test.
     */
    InMemoryPresenceRegistryTest() {
    }

    /**
     * A user stays online for 60 seconds after the last connection closed; a reconnect within that
     * time is not reported as coming online again.
     */
    @Test
    void gracePeriod() {
        InMemoryPresenceRegistry registry = new InMemoryPresenceRegistry();
        UUID user = UUID.randomUUID();
        Instant start = Instant.parse("2026-12-01T12:00:00Z");

        assertTrue(registry.connectionOpened(user, start));
        assertFalse(registry.connectionOpened(user, start));
        registry.connectionClosed(user, start.plusSeconds(1));
        registry.connectionClosed(user, start.plusSeconds(2));
        assertTrue(registry.isOnline(user));
        assertTrue(registry.expire(start.plusSeconds(61)).isEmpty());

        assertFalse(registry.connectionOpened(user, start.plusSeconds(30)));
        registry.connectionClosed(user, start.plusSeconds(40));
        assertTrue(registry.expire(start.plusSeconds(99)).isEmpty());
        assertEquals(List.of(user), registry.expire(start.plusSeconds(40).plus(Duration.ofSeconds(60))));
        assertFalse(registry.isOnline(user));
        assertTrue(registry.connectionOpened(user, start.plusSeconds(200)));
    }
}
