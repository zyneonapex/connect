package com.zyneonstudios.apex.connect.protocol.moderation;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Reason of a report.
 */
public enum ReportReason {

    /**
     * Spam or unwanted advertising.
     */
    SPAM("spam"),

    /**
     * Harassment, insults or threats.
     */
    HARASSMENT("harassment"),

    /**
     * Malicious files or links.
     */
    MALWARE("malware"),

    /**
     * Content that is inappropriate for the platform.
     */
    INAPPROPRIATE("inappropriate"),

    /**
     * Any other reason; the comment should explain it.
     */
    OTHER("other");

    /**
     * Wire and database representation.
     */
    private final String code;

    /**
     * Creates a constant.
     *
     * @param code wire and database representation
     */
    ReportReason(String code) {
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
    public static ReportReason fromCode(String code) {
        for (ReportReason value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
