package com.zyneonstudios.apex.connect.protocol.auth;

/**
 * Exchanges a refresh token for a new token pair. The presented refresh token becomes invalid.
 *
 * @param refreshToken the current refresh token
 */
public record RefreshRequest(String refreshToken) {
}
