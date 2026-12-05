package com.zyneonstudios.apex.connect.protocol;

/**
 * Basic constants of the Apex Connect protocol.
 */
public final class ApexProtocol {

    /**
     * Current protocol version. It is sent in the {@code v} field of every WebSocket envelope and
     * is part of the REST API path prefix.
     */
    public static final int VERSION = 1;

    /**
     * Path prefix of all REST endpoints of this protocol version.
     */
    public static final String API_PREFIX = "/v" + VERSION;

    /**
     * Path of the WebSocket endpoint of this protocol version.
     */
    public static final String WEBSOCKET_PATH = API_PREFIX + "/ws";

    /**
     * Client id of the NEX App.
     */
    public static final String CLIENT_NEX_APP = "nex-app";

    /**
     * Prefix of every access token issued by Apex Connect.
     */
    public static final String ACCESS_TOKEN_PREFIX = "apx_at_";

    /**
     * Prefix of every refresh token issued by Apex Connect.
     */
    public static final String REFRESH_TOKEN_PREFIX = "apx_rt_";

    /**
     * Prevents instantiation of this constants class.
     */
    private ApexProtocol() {
    }
}
