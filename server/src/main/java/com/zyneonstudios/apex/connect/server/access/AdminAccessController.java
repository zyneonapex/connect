package com.zyneonstudios.apex.connect.server.access;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.access.AccessModeSetting;
import com.zyneonstudios.apex.connect.protocol.access.AccessModeUpdate;
import com.zyneonstudios.apex.connect.protocol.access.Allowlist;
import com.zyneonstudios.apex.connect.protocol.access.AllowlistEntry;
import com.zyneonstudios.apex.connect.protocol.access.AllowlistUpdate;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;

/**
 * Admin endpoints for the access mode and the allowlist. Access requires the {@code admin} role.
 */
@RestController
@RequestMapping("/v1/admin/access")
class AdminAccessController {

    /**
     * Access mode and allowlist management.
     */
    private final AccessControl accessControl;

    /**
     * Creates the controller.
     *
     * @param accessControl access mode and allowlist management
     */
    AdminAccessController(AccessControl accessControl) {
        this.accessControl = accessControl;
    }

    /**
     * Returns the current access mode.
     *
     * @return the access mode setting
     */
    @GetMapping("/mode")
    AccessModeSetting mode() {
        return accessControl.mode();
    }

    /**
     * Switches the access mode.
     *
     * @param actor  the admin
     * @param update the new mode
     * @return the new setting
     */
    @PutMapping("/mode")
    AccessModeSetting setMode(@AuthenticationPrincipal ApexPrincipal actor, @RequestBody AccessModeUpdate update) {
        return accessControl.setMode(actor, update == null ? null : update.mode());
    }

    /**
     * Lists the allowlist.
     *
     * @return all entries, newest first
     */
    @GetMapping("/allowlist")
    Allowlist allowlist() {
        return new Allowlist(accessControl.list());
    }

    /**
     * Adds an account to the allowlist or updates its note.
     *
     * @param actor  the admin
     * @param userId Minecraft UUID
     * @param update optional body with a note
     * @return the entry after the change
     */
    @PutMapping("/allowlist/{userId}")
    AllowlistEntry allow(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID userId,
                         @RequestBody(required = false) AllowlistUpdate update) {
        return accessControl.allow(actor, userId, update == null ? null : update.note());
    }

    /**
     * Removes an account from the allowlist.
     *
     * @param actor  the admin
     * @param userId Minecraft UUID
     * @return {@code 204} on success
     */
    @DeleteMapping("/allowlist/{userId}")
    ResponseEntity<Void> remove(@AuthenticationPrincipal ApexPrincipal actor, @PathVariable UUID userId) {
        accessControl.remove(actor, userId);
        return ResponseEntity.noContent().build();
    }
}
