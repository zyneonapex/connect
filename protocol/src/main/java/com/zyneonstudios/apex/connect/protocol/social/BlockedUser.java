package com.zyneonstudios.apex.connect.protocol.social;

import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import java.time.Instant;

/**
 * A user blocked by the signed-in user. Also the data of the {@code block.added} event.
 *
 * @param user      the blocked user
 * @param blockedAt time of the block
 */
public record BlockedUser(UserProfile user, Instant blockedAt) {
}
