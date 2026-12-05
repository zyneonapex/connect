package com.zyneonstudios.apex.connect.server.auth;

import java.time.Instant;

/**
 * A newly issued access token.
 *
 * @param token     the token to hand to the client
 * @param expiresAt expiry of the token
 */
record IssuedAccessToken(String token, Instant expiresAt) {
}
