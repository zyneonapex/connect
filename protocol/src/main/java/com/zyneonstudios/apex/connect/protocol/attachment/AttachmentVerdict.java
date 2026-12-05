package com.zyneonstudios.apex.connect.protocol.attachment;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Result of the server's file check.
 */
public enum AttachmentVerdict {

    /**
     * The file was not recognized. Treat it as untrusted.
     */
    UNKNOWN("unknown"),

    /**
     * The file is known to be safe, for example a mod found on Modrinth by hash.
     */
    VERIFIED("verified"),

    /**
     * The file is known to be malicious and cannot be downloaded.
     */
    BLOCKED("blocked");

    /**
     * Wire and database representation.
     */
    private final String code;

    /**
     * Creates a constant.
     *
     * @param code wire and database representation
     */
    AttachmentVerdict(String code) {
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
    public static AttachmentVerdict fromCode(String code) {
        for (AttachmentVerdict value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
