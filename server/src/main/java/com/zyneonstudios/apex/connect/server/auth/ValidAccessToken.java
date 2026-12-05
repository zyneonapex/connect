package com.zyneonstudios.apex.connect.server.auth;

import java.time.Instant;

/**
 * A valid access token resolved to its caller.
 *
 * @param principal the caller
 * @param expiresAt expiry of the token
 */
public record ValidAccessToken(ApexPrincipal principal, Instant expiresAt) {
}
