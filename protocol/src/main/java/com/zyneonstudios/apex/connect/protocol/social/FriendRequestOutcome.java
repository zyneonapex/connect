package com.zyneonstudios.apex.connect.protocol.social;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Result of sending a friend request.
 */
public enum FriendRequestOutcome {

    /**
     * The request was stored and waits for the other user.
     */
    PENDING("pending"),

    /**
     * The other user had already sent a request, so both are friends now.
     */
    ACCEPTED("accepted");

    /**
     * Wire and database representation.
     */
    private final String code;

    /**
     * Creates a constant.
     *
     * @param code wire and database representation
     */
    FriendRequestOutcome(String code) {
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
    public static FriendRequestOutcome fromCode(String code) {
        for (FriendRequestOutcome value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
