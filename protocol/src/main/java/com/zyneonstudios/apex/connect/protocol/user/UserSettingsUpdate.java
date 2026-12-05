package com.zyneonstudios.apex.connect.protocol.user;

/**
 * Partial update of the privacy settings ({@code PATCH /v1/me/settings}). Fields that are
 * {@code null} keep their current value.
 *
 * @param presenceVisibility new presence visibility, or {@code null}
 * @param activityVisibility new activity visibility, or {@code null}
 * @param friendRequestsFrom new friend request policy, or {@code null}
 */
public record UserSettingsUpdate(
        PrivacyVisibility presenceVisibility,
        PrivacyVisibility activityVisibility,
        FriendRequestPolicy friendRequestsFrom) {
}
