package com.zyneonstudios.apex.connect.protocol.user;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Who may see a piece of information about a user.
 */
public enum PrivacyVisibility {

    /**
     * Accepted friends may see it.
     */
    FRIENDS("friends"),

    /**
     * Nobody may see it.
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
    PrivacyVisibility(String code) {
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
    public static PrivacyVisibility fromCode(String code) {
        for (PrivacyVisibility value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
