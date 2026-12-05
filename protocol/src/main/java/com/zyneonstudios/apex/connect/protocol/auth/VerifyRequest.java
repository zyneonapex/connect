package com.zyneonstudios.apex.connect.protocol.auth;

import java.util.UUID;

/**
 * Completes a login after the client called Mojang's {@code join} endpoint.
 *
 * @param challengeId id of the challenge from {@link ChallengeResponse}
 * @param username    Minecraft name of the account that called {@code join}
 * @param deviceName  optional human-readable name of the device, shown in the session list
 */
public record VerifyRequest(UUID challengeId, String username, String deviceName) {
}
