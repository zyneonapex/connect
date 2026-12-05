package com.zyneonstudios.apex.connect.protocol.realtime;

/**
 * WebSocket close codes used by the server.
 */
public final class CloseCodes {

    /**
     * Standard code: the server restarts. Reconnect after a short delay.
     */
    public static final int SERVICE_RESTART = 1012;

    /**
     * Standard code: the connection violated a rule, for example too many connections of one user.
     */
    public static final int POLICY_VIOLATION = 1008;

    /**
     * Standard code: a frame was larger than the limit.
     */
    public static final int TOO_BIG = 1009;

    /**
     * The send queue of the connection overflowed because the client reads too slowly. Reconnect
     * and resync through REST.
     */
    public static final int SLOW_CONSUMER = 4500;

    /**
     * The access token of the connection expired without {@code auth.renew}. Refresh and reconnect.
     */
    public static final int TOKEN_EXPIRED = 4001;

    /**
     * The session was revoked. Do not reconnect with the same refresh token.
     */
    public static final int SESSION_REVOKED = 4003;

    /**
     * No pong was received in time.
     */
    public static final int PING_TIMEOUT = 4008;

    /**
     * Prevents instantiation of this constants class.
     */
    private CloseCodes() {
    }
}
