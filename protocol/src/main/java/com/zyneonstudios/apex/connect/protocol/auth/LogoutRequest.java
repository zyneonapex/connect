package com.zyneonstudios.apex.connect.protocol.auth;

/**
 * Ends the session that a refresh token belongs to.
 *
 * @param refreshToken the current refresh token of the session
 */
public record LogoutRequest(String refreshToken) {
}
