package com.zyneonstudios.apex.connect.server.user;

/**
 * Lifecycle status of a user account.
 */
public enum UserStatus {

    /**
     * The account can be used normally.
     */
    ACTIVE("active"),

    /**
     * The user deleted the account; a new login reactivates an empty account.
     */
    DELETED("deleted");

    /**
     * Database representation of the status.
     */
    private final String code;

    /**
     * Creates a status.
     *
     * @param code database representation of the status
     */
    UserStatus(String code) {
        this.code = code;
    }

    /**
     * Returns the database representation of this status.
     *
     * @return the status code
     */
    public String code() {
        return code;
    }

    /**
     * Resolves a database status code.
     *
     * @param code the status code
     * @return the matching status
     * @throws IllegalArgumentException if the code is not known
     */
    public static UserStatus fromCode(String code) {
        for (UserStatus value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown user status: " + code);
    }
}
