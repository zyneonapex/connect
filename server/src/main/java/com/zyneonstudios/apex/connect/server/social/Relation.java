package com.zyneonstudios.apex.connect.server.social;

import java.time.Instant;

import com.zyneonstudios.apex.connect.protocol.user.PrivacyVisibility;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;

/**
 * A friendship or pending request from the point of view of one user, joined with the other
 * user's profile.
 *
 * @param other              profile of the other user
 * @param presenceVisibility presence setting of the other user
 * @param accepted           whether the friendship is accepted
 * @param incoming           for pending requests: whether the other user sent it
 * @param createdAt          time the request was sent
 * @param acceptedAt         time the request was accepted, or {@code null}
 */
record Relation(UserProfile other, PrivacyVisibility presenceVisibility, boolean accepted, boolean incoming,
                Instant createdAt, Instant acceptedAt) {
}
