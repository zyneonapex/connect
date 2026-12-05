package com.zyneonstudios.apex.connect.protocol.auth;

import java.time.Instant;
import java.util.UUID;

/**
 * A login challenge. The client passes {@code serverId} to Mojang's {@code join} endpoint and then
 * completes the login with a {@link VerifyRequest}.
 *
 * @param challengeId id of the challenge, needed for {@link VerifyRequest}
 * @param serverId    server id to send to Mojang's {@code join} endpoint
 * @param expiresAt   point in time after which the challenge can no longer be used
 */
public record ChallengeResponse(UUID challengeId, String serverId, Instant expiresAt) {
}
