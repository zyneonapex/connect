package com.zyneonstudios.apex.connect.server.social;

import java.time.Instant;
import java.util.UUID;

/**
 * A row of {@code friendships}: a pending request or an accepted friendship between two users.
 *
 * @param userLow     the smaller of both user ids
 * @param userHigh    the larger of both user ids
 * @param requestedBy user who sent the request
 * @param accepted    whether the request was accepted
 * @param createdAt   time the request was sent
 * @param acceptedAt  time the request was accepted, or {@code null}
 */
public record Friendship(UUID userLow, UUID userHigh, UUID requestedBy, boolean accepted, Instant createdAt,
                         Instant acceptedAt) {

    /**
     * Returns the other user of the pair.
     *
     * @param userId one of the two users
     * @return the other user
     */
    public UUID other(UUID userId) {
        return userLow.equals(userId) ? userHigh : userLow;
    }
}
