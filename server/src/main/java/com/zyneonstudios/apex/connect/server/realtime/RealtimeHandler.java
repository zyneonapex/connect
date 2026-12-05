package com.zyneonstudios.apex.connect.server.realtime;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.PongMessage;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.AbstractWebSocketHandler;

import com.zyneonstudios.apex.connect.protocol.chat.MessageLimits;
import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.realtime.AuthRenew;
import com.zyneonstudios.apex.connect.protocol.realtime.AuthRenewed;
import com.zyneonstudios.apex.connect.protocol.realtime.CloseCodes;
import com.zyneonstudios.apex.connect.protocol.realtime.ConnectionLimits;
import com.zyneonstudios.apex.connect.protocol.realtime.Envelope;
import com.zyneonstudios.apex.connect.protocol.realtime.EventTypes;
import com.zyneonstudios.apex.connect.protocol.realtime.Hello;
import com.zyneonstudios.apex.connect.protocol.realtime.OperationError;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import com.zyneonstudios.apex.connect.server.auth.AccessTokenService;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.auth.ValidAccessToken;
import com.zyneonstudios.apex.connect.server.error.ApexException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Handles the WebSocket endpoint {@code /v1/ws}: registers connections, greets them with
 * {@code hello}, dispatches client operations and answers pongs.
 */
@Component
class RealtimeHandler extends AbstractWebSocketHandler {

    /**
     * Logger of this class.
     */
    private static final Logger LOG = LoggerFactory.getLogger(RealtimeHandler.class);

    /**
     * Name of the WebSocket session attribute that holds the handshake's {@link ValidAccessToken}.
     */
    static final String TOKEN_ATTRIBUTE = "apex.token";

    /**
     * Name of the WebSocket session attribute that holds the {@link Connection}.
     */
    private static final String CONNECTION_ATTRIBUTE = "apex.connection";

    /**
     * Open connections.
     */
    private final ConnectionRegistry connections;

    /**
     * Serializes events.
     */
    private final Frames frames;

    /**
     * Resolves renewed access tokens.
     */
    private final AccessTokenService accessTokens;

    /**
     * Client operations by type.
     */
    private final Map<String, ClientOperation<?>> operations;

    /**
     * Listeners for opened and closed connections.
     */
    private final List<ConnectionListener> listeners;

    /**
     * JSON mapper of the application.
     */
    private final JsonMapper json;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the handler.
     *
     * @param connections  open connections
     * @param frames       serializes events
     * @param accessTokens resolves renewed access tokens
     * @param operations   client operation handlers
     * @param listeners    listeners for opened and closed connections
     * @param json         JSON mapper of the application
     * @param clock        application clock
     */
    RealtimeHandler(ConnectionRegistry connections, Frames frames, AccessTokenService accessTokens,
                    List<ClientOperation<?>> operations, List<ConnectionListener> listeners, JsonMapper json,
                    Clock clock) {
        this.connections = connections;
        this.frames = frames;
        this.accessTokens = accessTokens;
        this.operations = operations.stream().collect(Collectors.toMap(ClientOperation::type, Function.identity()));
        this.listeners = List.copyOf(listeners);
        this.json = json;
        this.clock = clock;
    }

    /**
     * Registers a new connection and sends {@code hello}. A connection beyond the per-user limit is
     * closed with {@link CloseCodes#POLICY_VIOLATION}.
     *
     * @param session the new WebSocket session
     */
    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        if (!(session.getAttributes().get(TOKEN_ATTRIBUTE) instanceof ValidAccessToken token)) {
            closeQuietly(session, new CloseStatus(CloseCodes.POLICY_VIOLATION, "Not authenticated"));
            return;
        }
        Instant now = clock.instant();
        Connection connection = new Connection(session, token, now);
        if (!connections.add(connection)) {
            connection.close(new CloseStatus(CloseCodes.POLICY_VIOLATION, "Too many connections"));
            return;
        }
        session.getAttributes().put(CONNECTION_ATTRIBUTE, connection);
        ApexPrincipal principal = token.principal();
        connection.send(frames.event(EventTypes.HELLO, null, new Hello(
                principal.sessionId(),
                new UserProfile(principal.userId(), principal.name(), principal.role()),
                now,
                token.expiresAt(),
                new ConnectionLimits(RealtimeLimits.MAX_FRAME_BYTES, RealtimeLimits.MAX_CONNECTIONS_PER_USER,
                        (int) RealtimeLimits.PING_INTERVAL.toSeconds(), MessageLimits.MAX_BODY_LENGTH))));
        for (ConnectionListener listener : listeners) {
            listener.connectionOpened(principal.userId());
        }
    }

    /**
     * Dispatches a client operation.
     *
     * @param session the WebSocket session
     * @param message the received frame
     */
    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        Connection connection = connection(session);
        if (connection == null) {
            return;
        }
        Envelope envelope;
        try {
            envelope = json.readValue(message.getPayload(), Envelope.class);
        } catch (JacksonException e) {
            sendError(connection, null, ErrorCode.INVALID_REQUEST, "The frame is not a valid envelope.");
            return;
        }
        if (envelope == null || envelope.type() == null) {
            sendError(connection, null, ErrorCode.INVALID_REQUEST, "The frame has no type.");
            return;
        }
        try {
            if (EventTypes.AUTH_RENEW.equals(envelope.type())) {
                renew(connection, envelope);
                return;
            }
            ClientOperation<?> operation = operations.get(envelope.type());
            if (operation == null) {
                sendError(connection, envelope.ref(), ErrorCode.UNSUPPORTED_OPERATION,
                        "Unsupported operation: " + envelope.type());
                return;
            }
            dispatch(operation, connection.principal(), envelope.data());
        } catch (ApexException e) {
            sendError(connection, envelope.ref(), e.code(), e.getMessage());
        } catch (JacksonException | IllegalArgumentException e) {
            sendError(connection, envelope.ref(), ErrorCode.INVALID_REQUEST, "The operation data is invalid.");
        } catch (RuntimeException e) {
            LOG.error("Client operation {} failed", envelope.type(), e);
            sendError(connection, envelope.ref(), ErrorCode.INTERNAL_ERROR, "Internal error.");
        }
    }

    /**
     * Records a pong.
     *
     * @param session the WebSocket session
     * @param message the pong
     */
    @Override
    protected void handlePongMessage(WebSocketSession session, PongMessage message) {
        Connection connection = connection(session);
        if (connection != null) {
            connection.ponged(clock.instant());
        }
    }

    /**
     * Closes the connection after a transport error.
     *
     * @param session   the WebSocket session
     * @param exception the error
     */
    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        LOG.debug("WebSocket transport error: {}", exception.getMessage());
        closeQuietly(session, CloseStatus.SERVER_ERROR);
    }

    /**
     * Unregisters a closed connection.
     *
     * @param session the WebSocket session
     * @param status  the close status
     */
    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        Connection connection = connection(session);
        if (connection != null && connections.remove(connection)) {
            for (ConnectionListener listener : listeners) {
                listener.connectionClosed(connection.userId());
            }
        }
    }

    /**
     * Applies {@code auth.renew}: the new token must be valid and belong to the same session.
     *
     * @param connection the connection
     * @param envelope   the operation
     */
    private void renew(Connection connection, Envelope envelope) {
        AuthRenew renew = json.convertValue(envelope.data(), AuthRenew.class);
        Optional<ValidAccessToken> token = accessTokens.resolve(renew == null ? null : renew.accessToken());
        if (token.isEmpty() || !token.get().principal().sessionId().equals(connection.sessionId())) {
            sendError(connection, envelope.ref(), ErrorCode.UNAUTHORIZED,
                    "The access token is invalid or belongs to another session.");
            return;
        }
        connection.renew(token.get());
        connection.send(frames.event(EventTypes.AUTH_RENEWED, envelope.ref(),
                new AuthRenewed(token.get().expiresAt())));
    }

    /**
     * Converts the data and runs an operation.
     *
     * @param operation the operation handler
     * @param caller    the user of the connection
     * @param data      the raw data
     * @param <T>       data type of the operation
     */
    private <T> void dispatch(ClientOperation<T> operation, ApexPrincipal caller, Object data) {
        T converted = data == null ? null : json.convertValue(data, operation.dataType());
        operation.handle(caller, converted);
    }

    /**
     * Sends an {@code error} event.
     *
     * @param connection the connection
     * @param ref        correlation id of the failed operation, or {@code null}
     * @param code       error code
     * @param detail     explanation
     */
    private void sendError(Connection connection, String ref, ErrorCode code, String detail) {
        connection.send(frames.event(EventTypes.ERROR, ref, new OperationError(code, detail)));
    }

    /**
     * Returns the connection registered for a session.
     *
     * @param session the WebSocket session
     * @return the connection, or {@code null} if it was rejected
     */
    private static Connection connection(WebSocketSession session) {
        return session.getAttributes().get(CONNECTION_ATTRIBUTE) instanceof Connection connection ? connection : null;
    }

    /**
     * Closes a session and ignores failures.
     *
     * @param session the WebSocket session
     * @param status  close status
     */
    private static void closeQuietly(WebSocketSession session, CloseStatus status) {
        try {
            session.close(status);
        } catch (IOException | RuntimeException e) {
            LOG.debug("Closing WebSocket failed: {}", e.getMessage());
        }
    }
}
