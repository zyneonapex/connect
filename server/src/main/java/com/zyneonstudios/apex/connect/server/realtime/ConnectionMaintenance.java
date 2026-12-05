package com.zyneonstudios.apex.connect.server.realtime;

import java.time.Clock;
import java.time.Instant;

import org.springframework.context.SmartLifecycle;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;

import com.zyneonstudios.apex.connect.protocol.realtime.CloseCodes;
import com.zyneonstudios.apex.connect.protocol.realtime.EventTypes;
import com.zyneonstudios.apex.connect.protocol.realtime.SessionExpiring;
import com.zyneonstudios.apex.connect.protocol.realtime.SessionRevoked;
import com.zyneonstudios.apex.connect.server.auth.AccessTokensDroppedEvent;
import com.zyneonstudios.apex.connect.server.auth.SessionEndedEvent;

/**
 * Keeps connections healthy: pings, token expiry, ended sessions and server shutdown.
 */
@Component
class ConnectionMaintenance implements SmartLifecycle {

    /**
     * Open connections.
     */
    private final ConnectionRegistry connections;

    /**
     * Serializes events.
     */
    private final Frames frames;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Whether the server accepts and keeps connections.
     */
    private volatile boolean running;

    /**
     * Creates the component.
     *
     * @param connections open connections
     * @param frames      serializes events
     * @param clock       application clock
     */
    ConnectionMaintenance(ConnectionRegistry connections, Frames frames, Clock clock) {
        this.connections = connections;
        this.frames = frames;
        this.clock = clock;
    }

    /**
     * Pings connections, closes dead ones and those whose token expired, and warns those whose
     * token expires soon.
     */
    @Scheduled(fixedDelay = 5_000, initialDelay = 5_000)
    void maintain() {
        Instant now = clock.instant();
        for (Connection connection : connections.all()) {
            if (!now.isBefore(connection.expiresAt())) {
                connection.close(new CloseStatus(CloseCodes.TOKEN_EXPIRED, "Access token expired"));
            } else if (connection.pongOverdue(now)) {
                connection.close(new CloseStatus(CloseCodes.PING_TIMEOUT, "Ping timeout"));
            } else {
                if (connection.needsExpiryWarning(now)) {
                    connection.send(frames.event(EventTypes.SESSION_EXPIRING, null,
                            new SessionExpiring(connection.expiresAt())));
                }
                connection.pingIfDue(now);
            }
        }
    }

    /**
     * Closes the connections of ended sessions.
     *
     * @param event the ended sessions
     */
    @EventListener
    void sessionEnded(SessionEndedEvent event) {
        String frame = frames.event(EventTypes.SESSION_REVOKED, null, new SessionRevoked("revoked"));
        for (Connection connection : connections.all()) {
            if (event.affects(connection.userId(), connection.sessionId())) {
                connection.send(frame);
                connection.close(new CloseStatus(CloseCodes.SESSION_REVOKED, "Session revoked"));
            }
        }
    }

    /**
     * Asks the connections of a user to renew their token soon, after the user's access tokens were
     * dropped.
     *
     * @param event the dropped tokens
     */
    @EventListener
    void accessTokensDropped(AccessTokensDroppedEvent event) {
        Instant deadline = clock.instant().plus(RealtimeLimits.DROPPED_TOKEN_GRACE);
        for (Connection connection : connections.ofUser(event.userId())) {
            connection.shortenExpiry(deadline);
            if (connection.needsExpiryWarning(clock.instant())) {
                connection.send(frames.event(EventTypes.SESSION_EXPIRING, null, new SessionExpiring(deadline)));
            }
        }
    }

    /**
     * Marks the component as running.
     */
    @Override
    public void start() {
        running = true;
    }

    /**
     * Closes all connections with {@link CloseCodes#SERVICE_RESTART} before the web server stops,
     * so that clients reconnect after a short delay.
     */
    @Override
    public void stop() {
        running = false;
        CloseStatus restart = new CloseStatus(CloseCodes.SERVICE_RESTART, "Server restart");
        for (Connection connection : connections.all()) {
            connection.close(restart);
        }
    }

    /**
     * Returns whether the component is running.
     *
     * @return {@code true} between start and stop
     */
    @Override
    public boolean isRunning() {
        return running;
    }

    /**
     * Stops before the web server's graceful shutdown.
     *
     * @return the lifecycle phase
     */
    @Override
    public int getPhase() {
        return Integer.MAX_VALUE;
    }
}
