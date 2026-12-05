package com.zyneonstudios.apex.connect.server.access;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.zyneonstudios.apex.connect.protocol.access.AccessMode;
import com.zyneonstudios.apex.connect.protocol.access.AccessModeSetting;
import com.zyneonstudios.apex.connect.protocol.access.AllowlistEntry;
import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.auth.SessionRevocation;
import com.zyneonstudios.apex.connect.server.config.ApexProperties;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.moderation.AuditLog;
import com.zyneonstudios.apex.connect.server.user.UserRecord;
import com.zyneonstudios.apex.connect.server.user.UserRepository;

/**
 * Decides who may sign in and manages the access mode and the allowlist.
 */
@Service
public class AccessControl {

    /**
     * Logger for access mode changes.
     */
    private static final Logger LOG = LoggerFactory.getLogger(AccessControl.class);

    /**
     * Maximum length of an allowlist note.
     */
    private static final int MAX_NOTE_LENGTH = 200;

    /**
     * Stored access mode.
     */
    private final AccessSettingsRepository settings;

    /**
     * Database access for the allowlist.
     */
    private final AllowlistRepository allowlist;

    /**
     * Database access for users.
     */
    private final UserRepository users;

    /**
     * Ends sessions of users who lose access.
     */
    private final SessionRevocation sessionRevocation;

    /**
     * Records admin actions.
     */
    private final AuditLog auditLog;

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
     * Cached access mode; {@code null} until first read. A single server instance owns the value.
     */
    private volatile AccessModeSetting cachedMode;

    /**
     * Creates the service.
     *
     * @param settings          stored access mode
     * @param allowlist         database access for the allowlist
     * @param users             database access for users
     * @param sessionRevocation ends sessions of users who lose access
     * @param auditLog          records admin actions
     * @param transactions      runs database work in transactions
     * @param properties        server configuration
     * @param clock             application clock
     */
    AccessControl(AccessSettingsRepository settings, AllowlistRepository allowlist, UserRepository users,
                  SessionRevocation sessionRevocation, AuditLog auditLog, TransactionTemplate transactions,
                  ApexProperties properties, Clock clock) {
        this.settings = settings;
        this.allowlist = allowlist;
        this.users = users;
        this.sessionRevocation = sessionRevocation;
        this.auditLog = auditLog;
        this.transactions = transactions;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Returns the current access mode.
     *
     * @return the stored mode, or the configured default if none was stored
     */
    public AccessModeSetting mode() {
        AccessModeSetting current = cachedMode;
        if (current == null) {
            current = settings.read()
                    .orElseGet(() -> new AccessModeSetting(properties.access().defaultMode(), null, null));
            cachedMode = current;
        }
        return current;
    }

    /**
     * Checks whether an account may sign in under the current access mode.
     *
     * @param userId Minecraft UUID
     * @param role   current role of the account, {@link UserRole#USER} for new accounts
     * @return {@code true} if the account is admitted
     */
    public boolean isAllowed(UUID userId, UserRole role) {
        return role != UserRole.USER || mode().mode() == AccessMode.OPEN || allowlist.contains(userId);
    }

    /**
     * Creates the error for an account that is not admitted.
     *
     * @return the {@code 403 not_on_allowlist} exception
     */
    public static ApexException notOnAllowlist() {
        return new ApexException(HttpStatus.FORBIDDEN, ErrorCode.NOT_ON_ALLOWLIST,
                "Apex Connect is currently invite-only.");
    }

    /**
     * Switches the access mode. Switching to {@link AccessMode#ALLOWLIST} ends the sessions of all
     * regular users who are not on the allowlist.
     *
     * @param actor the admin
     * @param mode  the new mode
     * @return the new setting
     */
    AccessModeSetting setMode(ApexPrincipal actor, AccessMode mode) {
        if (mode == null) {
            throw ApexException.invalidRequest("mode is required.");
        }
        Instant now = clock.instant();
        AccessMode previous = mode().mode();
        transactions.executeWithoutResult(status -> {
            settings.write(mode, actor.userId(), now);
            auditLog.record(actor.userId(), "access.mode", "server", null,
                    Map.of("from", previous.code(), "to", mode.code()));
        });
        cachedMode = new AccessModeSetting(mode, now, actor.userId());
        if (mode == AccessMode.ALLOWLIST) {
            List<UUID> locked = allowlist.findSignedInUsersNotOnAllowlist(now);
            locked.forEach(sessionRevocation::revokeAllSessions);
            LOG.info("Access mode set to allowlist, ended sessions of {} users", locked.size());
        } else {
            LOG.info("Access mode set to {}", mode.code());
        }
        return cachedMode;
    }

    /**
     * Lists the allowlist.
     *
     * @return all entries, newest first
     */
    List<AllowlistEntry> list() {
        return allowlist.findAll();
    }

    /**
     * Adds an account to the allowlist or updates its note.
     *
     * @param actor  the admin
     * @param userId Minecraft UUID
     * @param note   optional note
     * @return the entry after the change
     */
    AllowlistEntry allow(ApexPrincipal actor, UUID userId, String note) {
        String cleaned = note == null || note.isBlank() ? null : note.strip();
        if (cleaned != null && cleaned.length() > MAX_NOTE_LENGTH) {
            throw ApexException.invalidRequest("note must be at most " + MAX_NOTE_LENGTH + " characters.");
        }
        return transactions.execute(status -> {
            AllowlistEntry entry = allowlist.upsert(userId, cleaned, actor.userId(), clock.instant());
            auditLog.record(actor.userId(), "allowlist.add", "user", userId, Map.of());
            return entry;
        });
    }

    /**
     * Removes an account from the allowlist. In allowlist mode, a regular user also loses all
     * sessions.
     *
     * @param actor  the admin
     * @param userId Minecraft UUID
     */
    void remove(ApexPrincipal actor, UUID userId) {
        transactions.executeWithoutResult(status -> {
            if (!allowlist.delete(userId)) {
                throw ApexException.notFound("Account is not on the allowlist.");
            }
            auditLog.record(actor.userId(), "allowlist.remove", "user", userId, Map.of());
        });
        UserRole role = users.findById(userId).map(UserRecord::role).orElse(UserRole.USER);
        if (!isAllowed(userId, role)) {
            sessionRevocation.revokeAllSessions(userId);
        }
    }
}
