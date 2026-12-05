package com.zyneonstudios.apex.connect.server.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.server.config.ApexProperties;
import com.zyneonstudios.apex.connect.server.error.ApexException;

/**
 * Creates and consumes single-use login challenges. Challenges live in memory only.
 */
@Service
class ChallengeService {

    /**
     * Number of random bytes of a server id.
     */
    private static final int SERVER_ID_BYTES = 20;

    /**
     * Pending challenges by id.
     */
    private final Cache<UUID, Challenge> challenges;

    /**
     * Server configuration.
     */
    private final ApexProperties properties;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param properties server configuration
     * @param clock      application clock
     */
    ChallengeService(ApexProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.challenges = Caffeine.newBuilder()
                .expireAfterWrite(properties.auth().challengeTtl())
                .maximumSize(100_000)
                .build();
    }

    /**
     * Creates a challenge for an allowed client.
     *
     * @param clientId client application that wants to sign in
     * @return the new challenge
     * @throws ApexException if the client id is not allowed
     */
    Challenge create(String clientId) {
        if (clientId == null || !properties.auth().allowedClients().contains(clientId)) {
            throw new ApexException(HttpStatus.FORBIDDEN, ErrorCode.CLIENT_NOT_ALLOWED, "Client is not allowed.");
        }
        Instant expiresAt = clock.instant().plus(properties.auth().challengeTtl());
        Challenge challenge = new Challenge(UUID.randomUUID(), OpaqueTokens.randomHex(SERVER_ID_BYTES), clientId,
                expiresAt);
        challenges.put(challenge.id(), challenge);
        return challenge;
    }

    /**
     * Removes a challenge and returns it if it was still valid. A challenge can only be consumed
     * once.
     *
     * @param id id of the challenge, may be {@code null}
     * @return the challenge, or empty if it is unknown, used or expired
     */
    Optional<Challenge> consume(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        Challenge challenge = challenges.asMap().remove(id);
        if (challenge == null || !challenge.expiresAt().isAfter(clock.instant())) {
            return Optional.empty();
        }
        return Optional.of(challenge);
    }
}
