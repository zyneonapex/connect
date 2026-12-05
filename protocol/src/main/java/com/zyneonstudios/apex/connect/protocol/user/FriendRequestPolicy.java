package com.zyneonstudios.apex.connect.protocol.user;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Who may send a user friend requests.
 */
public enum FriendRequestPolicy {

    /**
     * Every Apex user who is not blocked.
     */
    EVERYONE("everyone"),

    /**
     * Nobody; the user can still send requests.
     */
    NOBODY("nobody");

    /**
     * Wire and database representation.
     */
    private final String code;

    /**
     * Creates a constant.
     *
     * @param code wire and database representation
     */
    FriendRequestPolicy(String code) {
        this.code = code;
    }

    /**
     * Returns the wire and database representation.
     *
     * @return the code
     */
    @JsonValue
    public String code() {
        return code;
    }

    /**
     * Resolves a code.
     *
     * @param code the code as received, may be {@code null}
     * @return the matching constant, or {@code null} if the code is not known
     */
    @JsonCreator
    public static FriendRequestPolicy fromCode(String code) {
        for (FriendRequestPolicy value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
