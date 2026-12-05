package com.zyneonstudios.apex.connect.server.auth;

import java.time.Instant;
import java.util.UUID;

/**
 * A pending login challenge.
 *
 * @param id        id of the challenge
 * @param serverId  server id the client must pass to Mojang's {@code join}
 * @param clientId  client application that requested the challenge
 * @param expiresAt expiry of the challenge
 */
record Challenge(UUID id, String serverId, String clientId, Instant expiresAt) {
}
