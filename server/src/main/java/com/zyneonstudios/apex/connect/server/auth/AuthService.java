package com.zyneonstudios.apex.connect.server.auth;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.zyneonstudios.apex.connect.protocol.ApexProtocol;
import com.zyneonstudios.apex.connect.protocol.auth.ChallengeRequest;
import com.zyneonstudios.apex.connect.protocol.auth.ChallengeResponse;
import com.zyneonstudios.apex.connect.protocol.auth.LogoutRequest;
import com.zyneonstudios.apex.connect.protocol.auth.RefreshRequest;
import com.zyneonstudios.apex.connect.protocol.auth.SessionInfo;
import com.zyneonstudios.apex.connect.protocol.auth.SessionList;
import com.zyneonstudios.apex.connect.protocol.auth.TokenResponse;
import com.zyneonstudios.apex.connect.protocol.auth.VerifyRequest;
import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.access.AccessControl;
import com.zyneonstudios.apex.connect.server.config.ApexProperties;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.moderation.Bans;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimiter;
import com.zyneonstudios.apex.connect.server.ratelimit.RateLimits;
import com.zyneonstudios.apex.connect.server.user.UserRecord;
import com.zyneonstudios.apex.connect.server.user.UserRepository;
import com.zyneonstudios.apex.connect.server.user.UserStatus;

/**
 * Login, token refresh, logout and session management.
 */
@Service
class AuthService {

    /**
     * Logger for security-relevant events.
     */
    private static final Logger LOG = LoggerFactory.getLogger(AuthService.class);

    /**
     * Valid Minecraft names.
     */
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{1,16}");

    /**
     * Maximum length of a device name.
     */
    private static final int MAX_DEVICE_NAME_LENGTH = 64;

    /**
     * Result of a refresh transaction. Errors are returned instead of thrown so that revocations
     * made in the transaction are committed.
     *
     * @param response      the new tokens on success
     * @param error         the error to report on failure
     * @param revokedFamily session whose access tokens must be dropped, or {@code null}
     */
    private record RefreshOutcome(TokenResponse response, ApexException error, UUID revokedFamily) {
    }

    /**
     * Login challenges.
     */
    private final ChallengeService challenges;

    /**
     * Mojang session server.
     */
    private final MojangSessionClient mojang;

    /**
     * Access mode and allowlist.
     */
    private final AccessControl accessControl;

    /**
     * Ban checks.
     */
    private final Bans bans;

    /**
     * Database access for users.
     */
    private final UserRepository users;

    /**
     * Database access for refresh tokens.
     */
    private final RefreshTokenRepository refreshTokens;

    /**
     * In-memory access tokens.
     */
    private final AccessTokenService accessTokens;

    /**
     * Ends sessions.
     */
    private final SessionRevocation sessionRevocation;

    /**
     * Rate limiter for login endpoints and Mojang calls.
     */
    private final RateLimiter rateLimiter;

    /**
     * Runs database work in transactions.
     */
    private final TransactionTemplate transactions;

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
     * @param challenges        login challenges
     * @param mojang            Mojang session server
     * @param accessControl     access mode and allowlist
     * @param bans              ban checks
     * @param users             database access for users
     * @param refreshTokens     database access for refresh tokens
     * @param accessTokens      in-memory access tokens
     * @param sessionRevocation ends sessions
     * @param rateLimiter       rate limiter for login endpoints and Mojang calls
     * @param transactions      runs database work in transactions
     * @param properties        server configuration
     * @param clock             application clock
     */
    AuthService(ChallengeService challenges, MojangSessionClient mojang, AccessControl accessControl, Bans bans,
                UserRepository users, RefreshTokenRepository refreshTokens, AccessTokenService accessTokens,
                SessionRevocation sessionRevocation, RateLimiter rateLimiter, TransactionTemplate transactions,
                ApexProperties properties, Clock clock) {
        this.challenges = challenges;
        this.mojang = mojang;
        this.accessControl = accessControl;
        this.bans = bans;
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.accessTokens = accessTokens;
        this.sessionRevocation = sessionRevocation;
        this.rateLimiter = rateLimiter;
        this.transactions = transactions;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Starts a login.
     *
     * @param request  the challenge request
     * @param clientIp IP address of the caller, used for rate limiting
     * @return the challenge
     */
    ChallengeResponse challenge(ChallengeRequest request, String clientIp) {
        rateLimiter.consume(RateLimits.AUTH_CHALLENGE, clientIp);
        if (request == null) {
            throw ApexException.invalidRequest("Request body is required.");
        }
        Challenge challenge = challenges.create(request.clientId());
        return new ChallengeResponse(challenge.id(), challenge.serverId(), challenge.expiresAt());
    }

    /**
     * Completes a login after the client called Mojang's {@code join}.
     *
     * @param request  the verify request
     * @param clientIp IP address of the caller, used for rate limiting
     * @return tokens for the new session
     */
    TokenResponse verify(VerifyRequest request, String clientIp) {
        rateLimiter.consume(RateLimits.AUTH_VERIFY, clientIp);
        if (request == null) {
            throw ApexException.invalidRequest("Request body is required.");
        }
        if (request.username() == null || !USERNAME.matcher(request.username()).matches()) {
            throw ApexException.invalidRequest("username is not a valid Minecraft name.");
        }
        String deviceName = normalizeDeviceName(request.deviceName());
        Challenge challenge = challenges.consume(request.challengeId())
                .orElseThrow(() -> new ApexException(HttpStatus.BAD_REQUEST, ErrorCode.CHALLENGE_INVALID,
                        "The challenge is unknown, expired or was already used."));
        rateLimiter.tryConsume(RateLimits.MOJANG_HAS_JOINED, RateLimits.GLOBAL_KEY).ifPresent(wait -> {
            throw new ApexException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.MOJANG_UNAVAILABLE,
                    "Too many logins right now.", wait);
        });
        MojangProfile profile = mojang.hasJoined(request.username(), challenge.serverId())
                .orElseThrow(() -> new ApexException(HttpStatus.UNAUTHORIZED, ErrorCode.MOJANG_VERIFICATION_FAILED,
                        "Mojang did not confirm the join."));
        bans.requireNotBanned(profile.id());
        UserRole role = users.findById(profile.id()).map(UserRecord::role).orElse(UserRole.USER);
        if (!accessControl.isAllowed(profile.id(), role)) {
            throw AccessControl.notOnAllowlist();
        }
        Instant now = clock.instant();
        TokenResponse response = transactions.execute(status -> {
            UserRecord user = users.upsertOnLogin(profile.id(), profile.name(), now);
            return issueTokens(user, UUID.randomUUID(), challenge.clientId(), deviceName, now);
        });
        LOG.info("User {} signed in with client {}", profile.id(), challenge.clientId());
        return response;
    }

    /**
     * Exchanges a refresh token for a new token pair.
     *
     * @param request  the refresh request
     * @param clientIp IP address of the caller, used for rate limiting
     * @return the new tokens
     */
    TokenResponse refresh(RefreshRequest request, String clientIp) {
        rateLimiter.consume(RateLimits.AUTH_REFRESH, clientIp);
        String token = request == null ? null : request.refreshToken();
        if (!OpaqueTokens.hasShape(token, ApexProtocol.REFRESH_TOKEN_PREFIX)) {
            throw invalidRefreshToken();
        }
        byte[] hash = OpaqueTokens.hash(token);
        Instant now = clock.instant();
        RefreshOutcome outcome = transactions.execute(status -> refreshInTransaction(hash, now));
        if (outcome.revokedFamily() != null) {
            sessionRevocation.dropSessionAccess(outcome.revokedFamily());
        }
        if (outcome.error() != null) {
            throw outcome.error();
        }
        return outcome.response();
    }

    /**
     * Ends the session of a refresh token. Unknown tokens are ignored so that the response does
     * not reveal whether a token exists.
     *
     * @param request  the logout request
     * @param clientIp IP address of the caller, used for rate limiting
     */
    void logout(LogoutRequest request, String clientIp) {
        rateLimiter.consume(RateLimits.AUTH_REFRESH, clientIp);
        String token = request == null ? null : request.refreshToken();
        if (!OpaqueTokens.hasShape(token, ApexProtocol.REFRESH_TOKEN_PREFIX)) {
            return;
        }
        byte[] hash = OpaqueTokens.hash(token);
        Optional<UUID> familyId = transactions.execute(status ->
                refreshTokens.findByHashForUpdate(hash).map(RefreshTokenRecord::familyId));
        familyId.ifPresent(sessionRevocation::revokeSession);
    }

    /**
     * Lists the active sessions of the caller.
     *
     * @param principal the caller
     * @return the sessions, newest login first
     */
    SessionList sessions(ApexPrincipal principal) {
        List<SessionInfo> sessions = refreshTokens.findActiveSessions(principal.userId(), clock.instant()).stream()
                .map(session -> new SessionInfo(
                        session.id(),
                        session.clientId(),
                        session.deviceName(),
                        session.createdAt(),
                        session.refreshedAt().equals(session.createdAt()) ? null : session.refreshedAt(),
                        session.id().equals(principal.sessionId())))
                .toList();
        return new SessionList(sessions);
    }

    /**
     * Ends one of the caller's sessions.
     *
     * @param principal the caller
     * @param sessionId id of the session to end
     */
    void endSession(ApexPrincipal principal, UUID sessionId) {
        if (!sessionRevocation.revokeSessionOfUser(principal.userId(), sessionId)) {
            throw ApexException.notFound("Session not found.");
        }
    }

    /**
     * Performs the database part of a refresh.
     *
     * @param hash hash of the presented refresh token
     * @param now  current time
     * @return the outcome
     */
    private RefreshOutcome refreshInTransaction(byte[] hash, Instant now) {
        Optional<RefreshTokenRecord> found = refreshTokens.findByHashForUpdate(hash);
        if (found.isEmpty()) {
            return new RefreshOutcome(null, invalidRefreshToken(), null);
        }
        RefreshTokenRecord current = found.get();
        if (current.revokedAt() != null || !current.expiresAt().isAfter(now)) {
            return new RefreshOutcome(null, invalidRefreshToken(), null);
        }
        if (current.rotatedAt() != null || !refreshTokens.markRotated(current.id(), now)) {
            refreshTokens.revokeFamily(current.familyId(), now);
            LOG.warn("Refresh token reuse detected for user {}, session {} revoked",
                    current.userId(), current.familyId());
            return new RefreshOutcome(null, invalidRefreshToken(), current.familyId());
        }
        Optional<UserRecord> user = users.findById(current.userId());
        if (user.isEmpty() || user.get().status() == UserStatus.DELETED) {
            refreshTokens.revokeFamily(current.familyId(), now);
            return new RefreshOutcome(null, invalidRefreshToken(), current.familyId());
        }
        Optional<ApexException> banned = bans.banError(current.userId());
        if (banned.isPresent()) {
            refreshTokens.revokeFamily(current.familyId(), now);
            return new RefreshOutcome(null, banned.get(), current.familyId());
        }
        if (!accessControl.isAllowed(current.userId(), user.get().role())) {
            refreshTokens.revokeFamily(current.familyId(), now);
            return new RefreshOutcome(null, AccessControl.notOnAllowlist(), current.familyId());
        }
        TokenResponse response = issueTokens(user.get(), current.familyId(), current.clientId(),
                current.deviceName(), now);
        return new RefreshOutcome(response, null, null);
    }

    /**
     * Stores a new refresh token and issues an access token for a session.
     *
     * @param user       the signed-in user
     * @param familyId   id of the session
     * @param clientId   client application of the session
     * @param deviceName device name of the session, may be {@code null}
     * @param now        current time
     * @return the token response
     */
    private TokenResponse issueTokens(UserRecord user, UUID familyId, String clientId, String deviceName,
                                      Instant now) {
        String refreshToken = OpaqueTokens.generate(ApexProtocol.REFRESH_TOKEN_PREFIX);
        Instant refreshExpiresAt = now.plus(properties.auth().refreshTokenTtl());
        refreshTokens.insert(user.id(), familyId, OpaqueTokens.hash(refreshToken), clientId, deviceName, now,
                refreshExpiresAt);
        ApexPrincipal principal = new ApexPrincipal(user.id(), user.name(), user.role(), familyId, clientId);
        IssuedAccessToken accessToken = accessTokens.issue(principal);
        return new TokenResponse(accessToken.token(), accessToken.expiresAt(), refreshToken, refreshExpiresAt,
                familyId, user.toProfile());
    }

    /**
     * Cleans up a device name supplied by the client.
     *
     * @param deviceName the raw device name, may be {@code null}
     * @return the name without control characters, trimmed and shortened, or {@code null}
     */
    static String normalizeDeviceName(String deviceName) {
        if (deviceName == null) {
            return null;
        }
        String cleaned = deviceName.replaceAll("\\p{Cntrl}", "").strip();
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.length() > MAX_DEVICE_NAME_LENGTH ? cleaned.substring(0, MAX_DEVICE_NAME_LENGTH) : cleaned;
    }

    /**
     * Creates the error for an unusable refresh token.
     *
     * @return the {@code 401 refresh_token_invalid} exception
     */
    private static ApexException invalidRefreshToken() {
        return new ApexException(HttpStatus.UNAUTHORIZED, ErrorCode.REFRESH_TOKEN_INVALID,
                "The refresh token is invalid.");
    }
}
