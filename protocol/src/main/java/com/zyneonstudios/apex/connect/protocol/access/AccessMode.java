package com.zyneonstudios.apex.connect.protocol.access;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Who may sign in to Apex Connect.
 */
public enum AccessMode {

    /**
     * Only accounts on the allowlist, plus moderators and admins.
     */
    ALLOWLIST("allowlist"),

    /**
     * Every Minecraft account.
     */
    OPEN("open");

    /**
     * Wire and database representation of the mode.
     */
    private final String code;

    /**
     * Creates a mode.
     *
     * @param code wire and database representation of the mode
     */
    AccessMode(String code) {
        this.code = code;
    }

    /**
     * Returns the wire and database representation of this mode.
     *
     * @return the mode code
     */
    @JsonValue
    public String code() {
        return code;
    }

    /**
     * Resolves a mode code.
     *
     * @param code the mode code
     * @return the matching mode
     * @throws IllegalArgumentException if the code is not known
     */
    @JsonCreator
    public static AccessMode fromCode(String code) {
        for (AccessMode value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown access mode: " + code);
    }
}
