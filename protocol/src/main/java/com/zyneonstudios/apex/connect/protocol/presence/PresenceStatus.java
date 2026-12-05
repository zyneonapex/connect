package com.zyneonstudios.apex.connect.protocol.presence;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Online status of a user as seen by a friend.
 */
public enum PresenceStatus {

    /**
     * At least one client of the user is connected.
     */
    ONLINE("online"),

    /**
     * No client is connected, or the user hides the online status.
     */
    OFFLINE("offline");

    /**
     * Wire and database representation.
     */
    private final String code;

    /**
     * Creates a constant.
     *
     * @param code wire and database representation
     */
    PresenceStatus(String code) {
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
    public static PresenceStatus fromCode(String code) {
        for (PresenceStatus value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
