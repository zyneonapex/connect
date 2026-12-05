package com.zyneonstudios.apex.connect.protocol.moderation;

import com.zyneonstudios.apex.connect.protocol.user.UserRole;

/**
 * Changes the role of a user.
 *
 * @param role the new role
 */
public record RoleUpdate(UserRole role) {
}
