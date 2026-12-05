package com.zyneonstudios.apex.connect.server.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.zyneonstudios.apex.connect.protocol.ApexProtocol;
import com.zyneonstudios.apex.connect.server.config.ApexProperties;

/**
 * Issues and checks access tokens. Tokens are kept in memory only and are lost on restart; clients
 * then obtain new ones with their refresh token.
 */
@Service
public class AccessTokenService {

    /**
     * Entry of the token cache.
     *
     * @param principal the caller the token belongs to
     * @param expiresAt expiry of the token
     */
    private record Entry(ApexPrincipal principal, Instant expiresAt) {
    }

    /**
     * Issued tokens by hex-encoded SHA-256 hash.
     */
    private final Cache<String, Entry> tokens;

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
    AccessTokenService(ApexProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.tokens = Caffeine.newBuilder()
                .expireAfterWrite(properties.auth().accessTokenTtl())
                .maximumSize(500_000)
                .build();
    }

    /**
     * Issues a new access token.
     *
     * @param principal the caller the token belongs to
     * @return the token and its expiry
     */
    IssuedAccessToken issue(ApexPrincipal principal) {
        String token = OpaqueTokens.generate(ApexProtocol.ACCESS_TOKEN_PREFIX);
        Instant expiresAt = clock.instant().plus(properties.auth().accessTokenTtl());
        tokens.put(key(token), new Entry(principal, expiresAt));
        return new IssuedAccessToken(token, expiresAt);
    }

    /**
     * Resolves an access token to its caller.
     *
     * @param token the presented token, may be {@code null}
     * @return the caller, or empty if the token is unknown, malformed or expired
     */
    public Optional<ApexPrincipal> authenticate(String token) {
        return resolve(token).map(ValidAccessToken::principal);
    }

    /**
     * Resolves an access token to its caller and expiry.
     *
     * @param token the presented token, may be {@code null}
     * @return the caller and the token's expiry, or empty if the token is unknown, malformed or
     *         expired
     */
    public Optional<ValidAccessToken> resolve(String token) {
        if (!OpaqueTokens.hasShape(token, ApexProtocol.ACCESS_TOKEN_PREFIX)) {
            return Optional.empty();
        }
        String key = key(token);
        Entry entry = tokens.getIfPresent(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (!entry.expiresAt().isAfter(clock.instant())) {
            tokens.invalidate(key);
            return Optional.empty();
        }
        return Optional.of(new ValidAccessToken(entry.principal(), entry.expiresAt()));
    }

    /**
     * Invalidates all access tokens of a session.
     *
     * @param sessionId id of the session
     */
    void revokeSession(UUID sessionId) {
        tokens.asMap().values().removeIf(entry -> entry.principal().sessionId().equals(sessionId));
    }

    /**
     * Invalidates all access tokens of a user.
     *
     * @param userId Minecraft UUID of the user
     */
    void revokeUser(UUID userId) {
        tokens.asMap().values().removeIf(entry -> entry.principal().userId().equals(userId));
    }

    /**
     * Computes the cache key of a token.
     *
     * @param token the token
     * @return the hex-encoded SHA-256 hash
     */
    private static String key(String token) {
        return HexFormat.of().formatHex(OpaqueTokens.hash(token));
    }
}
