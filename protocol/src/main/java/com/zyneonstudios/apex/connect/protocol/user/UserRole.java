package com.zyneonstudios.apex.connect.protocol.user;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Role of a user within Apex Connect.
 */
public enum UserRole {

    /**
     * Regular user.
     */
    USER("user"),

    /**
     * User who may handle reports.
     */
    MODERATOR("moderator"),

    /**
     * User with full administrative access.
     */
    ADMIN("admin");

    /**
     * Wire and database representation of the role.
     */
    private final String code;

    /**
     * Creates a role.
     *
     * @param code wire and database representation of the role
     */
    UserRole(String code) {
        this.code = code;
    }

    /**
     * Returns the wire and database representation of this role.
     *
     * @return the role code
     */
    @JsonValue
    public String code() {
        return code;
    }

    /**
     * Resolves a role code.
     *
     * @param code the role code
     * @return the matching role, or {@link #USER} if the code is not known
     */
    @JsonCreator
    public static UserRole fromCode(String code) {
        for (UserRole value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return USER;
    }
}
