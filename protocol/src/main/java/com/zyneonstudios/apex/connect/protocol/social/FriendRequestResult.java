package com.zyneonstudios.apex.connect.protocol.social;

import com.zyneonstudios.apex.connect.protocol.user.UserProfile;

/**
 * Result of sending a friend request.
 *
 * @param user    the receiver
 * @param outcome whether the request is pending or the users are friends now
 */
public record FriendRequestResult(UserProfile user, FriendRequestOutcome outcome) {
}
