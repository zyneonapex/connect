package com.zyneonstudios.apex.connect.server.realtime;

import java.time.Duration;

/**
 * Fixed limits of the real-time connection, as documented in {@code docs/ARCHITECTURE.md}.
 */
final class RealtimeLimits {

    /**
     * Maximum size of a frame sent by a client.
     */
    static final int MAX_FRAME_BYTES = 64 * 1024;

    /**
     * Maximum number of concurrent connections per user.
     */
    static final int MAX_CONNECTIONS_PER_USER = 5;

    /**
     * Interval of the server's WebSocket pings.
     */
    static final Duration PING_INTERVAL = Duration.ofSeconds(30);

    /**
     * Time without a pong after which a connection is considered dead.
     */
    static final Duration PONG_TIMEOUT = Duration.ofSeconds(75);

    /**
     * How long before the access token expires the client is asked to renew it.
     */
    static final Duration EXPIRY_WARNING = Duration.ofMinutes(5);

    /**
     * Grace period for a renewal after all access tokens of a user were dropped.
     */
    static final Duration DROPPED_TOKEN_GRACE = Duration.ofMinutes(1);

    /**
     * Maximum time a single send may block before the connection is considered unreliable.
     */
    static final int SEND_TIME_LIMIT_MILLIS = 10_000;

    /**
     * Maximum amount of queued outgoing data per connection before it is closed.
     */
    static final int SEND_BUFFER_LIMIT_BYTES = 1024 * 1024;

    /**
     * Prevents instantiation of this constants class.
     */
    private RealtimeLimits() {
    }
}
