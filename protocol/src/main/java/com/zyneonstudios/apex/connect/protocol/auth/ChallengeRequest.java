package com.zyneonstudios.apex.connect.protocol.auth;

/**
 * Starts a login.
 *
 * @param clientId id of the client application, for example
 *                 {@link com.zyneonstudios.apex.connect.protocol.ApexProtocol#CLIENT_NEX_APP}
 */
public record ChallengeRequest(String clientId) {
}
