package com.zyneonstudios.apex.connect.protocol.social;

import java.util.List;

/**
 * Friends and pending requests of the signed-in user ({@code GET /v1/friends}).
 *
 * @param friends  accepted friends
 * @param requests pending requests in both directions
 */
public record FriendList(List<Friend> friends, List<FriendRequest> requests) {
}
