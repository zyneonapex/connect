package com.zyneonstudios.apex.connect.protocol.realtime;

/**
 * Limits of the real-time connection, sent with {@code hello}.
 *
 * @param maxFrameBytes         maximum size of a frame the client may send
 * @param maxConnectionsPerUser maximum number of concurrent connections of one user
 * @param pingIntervalSeconds   interval of the server's WebSocket pings
 * @param maxMessageLength      maximum length of a message text
 */
public record ConnectionLimits(
        int maxFrameBytes,
        int maxConnectionsPerUser,
        int pingIntervalSeconds,
        int maxMessageLength) {
}
