package com.zyneonstudios.apex.connect.protocol.attachment;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Storage status of an attachment.
 */
public enum AttachmentStatus {

    /**
     * The upload is in progress.
     */
    UPLOADING("uploading"),

    /**
     * The file can be downloaded.
     */
    READY("ready"),

    /**
     * The file expired or was deleted; only the metadata is left.
     */
    DELETED("deleted");

    /**
     * Wire and database representation.
     */
    private final String code;

    /**
     * Creates a constant.
     *
     * @param code wire and database representation
     */
    AttachmentStatus(String code) {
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
    public static AttachmentStatus fromCode(String code) {
        for (AttachmentStatus value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return null;
    }
}
