package com.zyneonstudios.apex.connect.server.user;

import java.util.UUID;

import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;

/**
 * A user as stored in the database.
 *
 * @param id     Minecraft UUID of the user
 * @param name   current Minecraft name
 * @param role   role of the user
 * @param status lifecycle status of the account
 */
public record UserRecord(UUID id, String name, UserRole role, UserStatus status) {

    /**
     * Converts this record into the public profile.
     *
     * @return the profile as sent to clients
     */
    public UserProfile toProfile() {
        return new UserProfile(id, name, role);
    }
}
