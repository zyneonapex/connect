package com.zyneonstudios.apex.connect.protocol.auth;

import java.time.Instant;
import java.util.UUID;

import com.zyneonstudios.apex.connect.protocol.user.UserProfile;

/**
 * Tokens issued after a successful login or refresh.
 * <p>
 * Clients keep the access token in memory only and store the refresh token securely (for example
 * in the system keychain). Every refresh returns a new refresh token that replaces the old one.
 *
 * @param accessToken           bearer token for REST and WebSocket requests
 * @param accessTokenExpiresAt  expiry of the access token
 * @param refreshToken          token for {@link RefreshRequest} and {@link LogoutRequest}
 * @param refreshTokenExpiresAt expiry of the refresh token
 * @param sessionId             id of the session the tokens belong to
 * @param user                  profile of the signed-in user
 */
public record TokenResponse(
        String accessToken,
        Instant accessTokenExpiresAt,
        String refreshToken,
        Instant refreshTokenExpiresAt,
        UUID sessionId,
        UserProfile user) {
}
