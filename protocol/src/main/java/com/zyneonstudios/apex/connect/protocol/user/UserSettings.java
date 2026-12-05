package com.zyneonstudios.apex.connect.protocol.user;

/**
 * Privacy settings of the signed-in user.
 *
 * @param presenceVisibility who sees whether the user is online
 * @param activityVisibility who sees the user's activity, such as the running modpack
 * @param friendRequestsFrom who may send the user friend requests
 */
public record UserSettings(
        PrivacyVisibility presenceVisibility,
        PrivacyVisibility activityVisibility,
        FriendRequestPolicy friendRequestsFrom) {
}
