package com.zyneonstudios.apex.connect.server.user;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.zyneonstudios.apex.connect.protocol.user.PrivacyVisibility;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import com.zyneonstudios.apex.connect.protocol.user.UserSettings;
import com.zyneonstudios.apex.connect.protocol.user.UserSettingsUpdate;
import com.zyneonstudios.apex.connect.server.auth.ApexPrincipal;
import com.zyneonstudios.apex.connect.server.error.ApexException;
import com.zyneonstudios.apex.connect.server.presence.PresenceService;

/**
 * Endpoints for the signed-in user.
 */
@RestController
@RequestMapping("/v1/me")
class MeController {

    /**
     * Database access for users.
     */
    private final UserRepository users;

    /**
     * Tells friends about presence visibility changes.
     */
    private final PresenceService presence;

    /**
     * Creates the controller.
     *
     * @param users    database access for users
     * @param presence tells friends about presence visibility changes
     */
    MeController(UserRepository users, PresenceService presence) {
        this.users = users;
        this.presence = presence;
    }

    /**
     * Returns the profile of the signed-in user.
     *
     * @param principal the signed-in user
     * @return the current profile
     */
    @GetMapping
    UserProfile me(@AuthenticationPrincipal ApexPrincipal principal) {
        return users.findById(principal.userId())
                .map(UserRecord::toProfile)
                .orElseThrow(() -> ApexException.notFound("User not found."));
    }

    /**
     * Returns the privacy settings of the signed-in user.
     *
     * @param principal the signed-in user
     * @return the settings
     */
    @GetMapping("/settings")
    UserSettings settings(@AuthenticationPrincipal ApexPrincipal principal) {
        return users.findSettings(principal.userId())
                .orElseThrow(() -> ApexException.notFound("User not found."));
    }

    /**
     * Changes privacy settings. Friends are told when the presence visibility changes.
     *
     * @param principal the signed-in user
     * @param update    the changes; {@code null} fields keep their value
     * @return the settings after the change
     */
    @PatchMapping("/settings")
    UserSettings updateSettings(@AuthenticationPrincipal ApexPrincipal principal,
                                @RequestBody(required = false) UserSettingsUpdate update) {
        if (update == null) {
            throw ApexException.invalidRequest("A settings object is required.");
        }
        PrivacyVisibility before = settings(principal).presenceVisibility();
        users.updateSettings(principal.userId(), update);
        UserSettings after = settings(principal);
        if (after.presenceVisibility() != before) {
            presence.visibilityChanged(principal.userId());
        }
        return after;
    }
}
