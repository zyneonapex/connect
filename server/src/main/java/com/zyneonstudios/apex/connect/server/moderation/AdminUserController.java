package com.zyneonstudios.apex.connect.server.moderation;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.error.ErrorCode;
import com.zyneonstudios.apex.connect.protocol.moderation.RoleUpdate;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.auth.SessionRevocation;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.user.UserRecord;
import com.zyneonstudios.apex.connect.server.user.UserRepository;

/**
 * Admin endpoints for users. Access requires the {@code admin} role.
 */
@RestController
@RequestMapping("/v1/admin/users")
class AdminUserController {

    /**
     * Database access for users.
     */
    private final UserRepository users;

    /**
     * Drops access tokens so that role changes apply immediately.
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
     * Creates the controller.
     *
     * @param users             database access for users
     * @param sessionRevocation drops access tokens so that role changes apply immediately
     * @param auditLog          records admin actions
     * @param transactions      runs database work in transactions
     */
    AdminUserController(UserRepository users, SessionRevocation sessionRevocation, AuditLog auditLog,
                        TransactionTemplate transactions) {
        this.users = users;
        this.sessionRevocation = sessionRevocation;
        this.auditLog = auditLog;
        this.transactions = transactions;
    }

    /**
     * Changes the role of a user. The user's clients pick up the new role with their next request.
     *
     * @param actor  the admin
     * @param userId Minecraft UUID of the user
     * @param update the new role
     * @return the profile after the change
     */
    @PutMapping("/{userId}/role")
    UserProfile setRole(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID userId,
                        @RequestBody RoleUpdate update) {
        if (update == null || update.role() == null) {
            throw ApexException.invalidRequest("role is required.");
        }
        if (userId.equals(actor.userId())) {
            throw new ApexException(HttpStatus.FORBIDDEN, ErrorCode.FORBIDDEN, "You cannot change your own role.");
        }
        UserProfile profile = transactions.execute(status -> {
            UserRecord user = users.findById(userId).orElseThrow(() -> ApexException.notFound("User not found."));
            users.updateRole(userId, update.role());
            auditLog.record(actor.userId(), "user.role", "user", userId,
                    Map.of("from", user.role().code(), "to", update.role().code()));
            return new UserProfile(user.id(), user.name(), update.role());
        });
        sessionRevocation.dropAccessTokens(userId);
        return profile;
    }
}
