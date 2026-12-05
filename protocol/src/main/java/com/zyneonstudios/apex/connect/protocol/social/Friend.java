package com.zyneonstudios.apex.connect.protocol.social;

import com.zyneonstudios.apex.connect.protocol.presence.Presence;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import java.time.Instant;

/**
 * An accepted friend. Also the data of the {@code friend.added} event.
 *
 * @param user     the friend
 * @param since    time the friendship was accepted
 * @param presence current presence of the friend as visible to the current user
 */
public record Friend(UserProfile user, Instant since, Presence presence) {
}
