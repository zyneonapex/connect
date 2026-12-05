package com.zyneonstudios.apex.connect.protocol.moderation;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Processing status of a report.
 */
public enum ReportStatus {

    /**
     * Not handled yet.
     */
    OPEN("open"),

    /**
     * A moderator took action.
     */
    RESOLVED("resolved"),

    /**
     * A moderator decided that no action is needed.
     */
    DISMISSED("dismissed");

    /**
     * Wire and database representation.
     */
    private final String code;

    /**
     * Creates a constant.
     *
     * @param code wire and database representation
     */
    ReportStatus(String code) {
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
    public static ReportStatus fromCode(String code) {
        for (ReportStatus value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
