package com.zyneonstudios.apex.connect.protocol.social;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Direction of a pending friend request from the point of view of the receiver of the data.
 */
public enum FriendRequestDirection {

    /**
     * The other user sent the request.
     */
    INCOMING("incoming"),

    /**
     * The current user sent the request.
     */
    OUTGOING("outgoing");

    /**
     * Wire and database representation.
     */
    private final String code;

    /**
     * Creates a constant.
     *
     * @param code wire and database representation
     */
    FriendRequestDirection(String code) {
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
    public static FriendRequestDirection fromCode(String code) {
        for (FriendRequestDirection value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
