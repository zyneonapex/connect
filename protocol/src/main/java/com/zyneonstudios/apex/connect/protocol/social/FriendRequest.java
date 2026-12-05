package com.zyneonstudios.apex.connect.protocol.social;

import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import java.time.Instant;

/**
 * A pending friend request. Also the data of the {@code friend.request.created} event.
 *
 * @param user      the other user
 * @param direction whether the other user or the current user sent the request
 * @param createdAt time the request was sent
 */
public record FriendRequest(UserProfile user, FriendRequestDirection direction, Instant createdAt) {
}
