package com.zyneonstudios.apex.connect.server.realtime;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PingMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.SessionLimitExceededException;

import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.auth.ValidAccessToken;

/**
 * One open WebSocket connection of a user.
 * <p>
 * Sending is thread-safe and bounded: if the client reads too slowly, the connection is closed
 * with {@link com.zyneonstudios.apex.connect.protocol.realtime.CloseCodes#SLOW_CONSUMER}.
 */
final class Connection {

    /**
     * Logger of this class.
     */
    private static final Logger LOG = LoggerFactory.getLogger(Connection.class);

    /**
     * The WebSocket session, decorated for concurrent, bounded sending.
     */
    private final WebSocketSession session;

    /**
     * The user of the connection.
     */
    private final UUID userId;

    /**
     * The session (token family) of the connection.
     */
    private final UUID sessionId;

    /**
     * Caller as resolved from the most recent access token.
     */
    private volatile ApexPrincipal principal;

    /**
     * Time at which the connection is closed unless the client renews its token.
     */
    private volatile Instant expiresAt;

    /**
     * Whether {@code session.expiring} was sent for the current {@link #expiresAt}.
     */
    private volatile boolean expiryWarned;

    /**
     * Time of the last ping sent.
     */
    private volatile Instant lastPing;

    /**
     * Time of the last pong received, or of the connection start.
     */
    private volatile Instant lastPong;

    /**
     * Creates a connection.
     *
     * @param session the raw WebSocket session
     * @param token   the access token used for the handshake
     * @param now     current time
     */
    Connection(WebSocketSession session, ValidAccessToken token, Instant now) {
        this.session = new ConcurrentWebSocketSessionDecorator(session,
                RealtimeLimits.SEND_TIME_LIMIT_MILLIS, RealtimeLimits.SEND_BUFFER_LIMIT_BYTES);
        this.principal = token.principal();
        this.userId = token.principal().userId();
        this.sessionId = token.principal().sessionId();
        this.expiresAt = token.expiresAt();
        this.lastPing = now;
        this.lastPong = now;
    }

    /**
     * Returns the user of the connection.
     *
     * @return Minecraft UUID of the user
     */
    UUID userId() {
        return userId;
    }

    /**
     * Returns the session of the connection.
     *
     * @return the session id
     */
    UUID sessionId() {
        return sessionId;
    }

    /**
     * Returns the caller as resolved from the most recent access token.
     *
     * @return the principal
     */
    ApexPrincipal principal() {
        return principal;
    }

    /**
     * Returns the id of the underlying WebSocket session.
     *
     * @return the WebSocket session id
     */
    String id() {
        return session.getId();
    }

    /**
     * Returns the time at which the connection is closed unless the client renews its token.
     *
     * @return the deadline
     */
    Instant expiresAt() {
        return expiresAt;
    }

    /**
     * Applies a renewed access token.
     *
     * @param token the new token, already checked to belong to this connection's session
     */
    void renew(ValidAccessToken token) {
        this.principal = token.principal();
        this.expiresAt = token.expiresAt();
        this.expiryWarned = false;
    }

    /**
     * Moves the deadline forward to make the client renew soon, for example after the user's
     * access tokens were dropped.
     *
     * @param deadline the new deadline; ignored if it is later than the current one
     */
    void shortenExpiry(Instant deadline) {
        if (deadline.isBefore(expiresAt)) {
            this.expiresAt = deadline;
            this.expiryWarned = false;
        }
    }

    /**
     * Checks whether the expiry warning has to be sent.
     *
     * @param now current time
     * @return {@code true} once per deadline when it is within the warning period
     */
    boolean needsExpiryWarning(Instant now) {
        if (expiryWarned || now.isBefore(expiresAt.minus(RealtimeLimits.EXPIRY_WARNING))) {
            return false;
        }
        expiryWarned = true;
        return true;
    }

    /**
     * Records a received pong.
     *
     * @param now current time
     */
    void ponged(Instant now) {
        this.lastPong = now;
    }

    /**
     * Checks whether the client stopped answering pings.
     *
     * @param now current time
     * @return {@code true} if no pong arrived within the timeout
     */
    boolean pongOverdue(Instant now) {
        return lastPong.plus(RealtimeLimits.PONG_TIMEOUT).isBefore(now);
    }

    /**
     * Sends a ping if the ping interval has passed.
     *
     * @param now current time
     */
    void pingIfDue(Instant now) {
        if (now.isBefore(lastPing.plus(RealtimeLimits.PING_INTERVAL))) {
            return;
        }
        lastPing = now;
        try {
            session.sendMessage(new PingMessage(ByteBuffer.allocate(0)));
        } catch (IOException | RuntimeException e) {
            close(new CloseStatus(1011, "Ping failed"));
        }
    }

    /**
     * Sends a serialized frame. Failures close the connection; the client resyncs after
     * reconnecting.
     *
     * @param json the frame as JSON
     */
    void send(String json) {
        if (!session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(new TextMessage(json));
        } catch (SessionLimitExceededException e) {
            LOG.debug("Closed slow connection of user {}", userId);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Sending to user {} failed: {}", userId, e.getMessage());
            close(new CloseStatus(1011, "Send failed"));
        }
    }

    /**
     * Closes the connection.
     *
     * @param status close code and reason
     */
    void close(CloseStatus status) {
        try {
            session.close(status);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Closing connection of user {} failed: {}", userId, e.getMessage());
        }
    }
}
