/**
 * Requests and responses of the authentication API.
 * <p>
 * Login flow: {@link com.zyneonstudios.apex.connect.protocol.auth.ChallengeRequest} →
 * Mojang {@code join} with the returned server id →
 * {@link com.zyneonstudios.apex.connect.protocol.auth.VerifyRequest} →
 * {@link com.zyneonstudios.apex.connect.protocol.auth.TokenResponse}.
 */
package com.zyneonstudios.apex.connect.protocol.auth;
