package com.zyneonstudios.apex.connect.server.moderation;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.error.ProblemFields;
import com.zyneonstudios.apex.connect.protocol.moderation.Ban;
import com.zyneonstudios.apex.connect.protocol.moderation.BanRequest;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.auth.SessionRevocation;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.user.UserRecord;
import com.zyneonstudios.apex.connect.server.user.UserRepository;

/**
 * Issues, lifts and checks bans.
 */
@Service
public class Bans {

    /**
     * Maximum length of a ban or lift reason.
     */
    private static final int MAX_REASON_LENGTH = 500;

    /**
     * Maximum number of bans returned by a list without a user filter.
     */
    private static final int MAX_LIST_SIZE = 500;

    /**
     * Database access for bans.
     */
    private final BanRepository repository;

    /**
     * Database access for users.
     */
    private final UserRepository users;

    /**
     * Ends sessions of banned users.
     */
    private final SessionRevocation sessionRevocation;

    /**
     * Records moderation actions.
     */
    private final AuditLog auditLog;

    /**
     * Runs database work in transactions.
     */
    private final TransactionTemplate transactions;

    /**
     * Application clock.
     */
    private final Clock clock;

    /**
     * Creates the service.
     *
     * @param repository        database access for bans
     * @param users             database access for users
     * @param sessionRevocation ends sessions of banned users
     * @param auditLog          records moderation actions
     * @param transactions      runs database work in transactions
     * @param clock             application clock
     */
    Bans(BanRepository repository, UserRepository users, SessionRevocation sessionRevocation, AuditLog auditLog,
         TransactionTemplate transactions, Clock clock) {
        this.repository = repository;
        this.users = users;
        this.sessionRevocation = sessionRevocation;
        this.auditLog = auditLog;
        this.transactions = transactions;
        this.clock = clock;
    }

    /**
     * Fails if an account is currently banned.
     *
     * @param userId the account
     * @throws ApexException {@code 403 account_banned} with reason and expiry if banned
     */
    public void requireNotBanned(UUID userId) {
        Optional<Ban> ban = repository.findActive(userId, clock.instant());
        if (ban.isPresent()) {
            throw bannedError(ban.get());
        }
    }

    /**
     * Checks whether an account is currently banned, without throwing.
     *
     * @param userId the account
     * @return the {@code 403 account_banned} error to report, or empty if the account is not banned
     */
    public Optional<ApexException> banError(UUID userId) {
        return repository.findActive(userId, clock.instant()).map(Bans::bannedError);
    }

    /**
     * Creates the error for a banned account.
     *
     * @param ban the applying ban
     * @return the {@code 403 account_banned} exception
     */
    static ApexException bannedError(Ban ban) {
        return new ApexException(HttpStatus.FORBIDDEN, ErrorCode.ACCOUNT_BANNED, "The account is banned.")
                .withProperty(ProblemFields.BAN_REASON, ban.reason())
                .withProperty(ProblemFields.BAN_EXPIRES_AT,
                        ban.expiresAt() == null ? null : ban.expiresAt().toString());
    }

    /**
     * Bans an account and ends all of its sessions.
     *
     * @param actor   the moderator
     * @param request the ban request
     * @return the new ban
     */
    Ban ban(ApexPrincipal actor, BanRequest request) {
        if (request == null || request.userId() == null) {
            throw ApexException.invalidRequest("userId is required.");
        }
        String reason = requireReason(request.reason());
        Instant now = clock.instant();
        if (request.expiresAt() != null && !request.expiresAt().isAfter(now)) {
            throw ApexException.invalidRequest("expiresAt must be in the future.");
        }
        if (request.userId().equals(actor.userId())) {
            throw new ApexException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, "You cannot ban yourself.");
        }
        UserRole actorRole = currentRole(actor.userId());
        UserRole targetRole = currentRole(request.userId());
        if (rank(targetRole) >= rank(actorRole)) {
            throw new ApexException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN,
                    "You cannot ban a user with the same or a higher role.");
        }
        Ban ban = transactions.execute(status -> {
            Ban created = repository.insert(request.userId(), reason, request.expiresAt(), actor.userId(), now);
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("banId", created.id().toString());
            details.put("reason", reason);
            details.put("expiresAt", request.expiresAt() == null ? "permanent" : request.expiresAt().toString());
            auditLog.record(actor.userId(), "ban.create", "user", request.userId(), details);
            return created;
        });
        sessionRevocation.revokeAllSessions(request.userId());
        return ban;
    }

    /**
     * Lifts a ban.
     *
     * @param actor  the moderator
     * @param banId  id of the ban
     * @param reason optional reason
     * @return the ban after lifting
     */
    Ban lift(ApexPrincipal actor, UUID banId, String reason) {
        String cleaned = reason == null || reason.isBlank() ? null : reason.strip();
        if (cleaned != null && cleaned.length() > MAX_REASON_LENGTH) {
            throw ApexException.invalidRequest("reason must be at most " + MAX_REASON_LENGTH + " characters.");
        }
        Instant now = clock.instant();
        return transactions.execute(status -> {
            Ban ban = repository.findById(banId, now).orElseThrow(() -> ApexException.notFound("Ban not found."));
            if (!repository.lift(banId, actor.userId(), cleaned, now)) {
                throw new ApexException(HttpStatus.CONFLICT, ErrorCode.CONFLICT, "The ban was already lifted.");
            }
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("banId", banId.toString());
            if (cleaned != null) {
                details.put("reason", cleaned);
            }
            auditLog.record(actor.userId(), "ban.lift", "user", ban.userId(), details);
            return repository.findById(banId, now).orElseThrow();
        });
    }

    /**
     * Lists bans.
     *
     * @param userId account to list all bans for, or {@code null} to list all active bans
     * @return the bans, newest first
     */
    List<Ban> list(UUID userId) {
        Instant now = clock.instant();
        return userId == null ? repository.findAllActive(now, MAX_LIST_SIZE) : repository.findByUser(userId, now);
    }

    /**
     * Validates and cleans up a ban reason.
     *
     * @param reason the raw reason
     * @return the trimmed reason
     */
    private static String requireReason(String reason) {
        String cleaned = reason == null ? "" : reason.strip();
        if (cleaned.isEmpty() || cleaned.length() > MAX_REASON_LENGTH) {
            throw ApexException.invalidRequest("reason must be 1 to " + MAX_REASON_LENGTH + " characters.");
        }
        return cleaned;
    }

    /**
     * Reads the current role of a user from the database.
     *
     * @param userId the user
     * @return the role, {@link UserRole#USER} if the user never signed in
     */
    private UserRole currentRole(UUID userId) {
        return users.findById(userId).map(UserRecord::role).orElse(UserRole.USER);
    }

    /**
     * Orders roles by privilege.
     *
     * @param role the role
     * @return a number that is higher for more privileged roles
     */
    static int rank(UserRole role) {
        return switch (role) {
            case USER -> 0;
            case MODERATOR -> 1;
            case ADMIN -> 2;
        };
    }
}
