package com.zyneonstudios.apex.connect.protocol.error;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Stable, machine-readable error codes of the Apex Connect API.
 * <p>
 * Clients must treat unknown codes as {@link #UNKNOWN} and fall back to the HTTP status.
 */
public enum ErrorCode {

    /**
     * The request is malformed or contains invalid values.
     */
    INVALID_REQUEST("invalid_request"),

    /**
     * No valid access token was presented.
     */
    UNAUTHORIZED("unauthorized"),

    /**
     * The authenticated user may not perform this action.
     */
    FORBIDDEN("forbidden"),

    /**
     * The requested resource does not exist or is not visible to the user.
     */
    NOT_FOUND("not_found"),

    /**
     * The request conflicts with the current state of the resource.
     */
    CONFLICT("conflict"),

    /**
     * A rate limit was exceeded. The {@code Retry-After} header says when to try again.
     */
    RATE_LIMITED("rate_limited"),

    /**
     * The server is in allowlist mode and the Minecraft account is not on the allowlist.
     */
    NOT_ON_ALLOWLIST("not_on_allowlist"),

    /**
     * The account is banned. The problem response contains
     * {@value ProblemFields#BAN_REASON} and, for temporary bans, {@value ProblemFields#BAN_EXPIRES_AT}.
     */
    ACCOUNT_BANNED("account_banned"),

    /**
     * The client id is not allowed to sign in.
     */
    CLIENT_NOT_ALLOWED("client_not_allowed"),

    /**
     * The login challenge is unknown, expired or was already used.
     */
    CHALLENGE_INVALID("challenge_invalid"),

    /**
     * Mojang did not confirm that the client joined with the challenge's server id.
     */
    MOJANG_VERIFICATION_FAILED("mojang_verification_failed"),

    /**
     * The Mojang session server could not be reached. The {@code Retry-After} header says when to
     * try again.
     */
    MOJANG_UNAVAILABLE("mojang_unavailable"),

    /**
     * The refresh token is unknown, expired, revoked or was already used.
     */
    REFRESH_TOKEN_INVALID("refresh_token_invalid"),

    /**
     * The action requires the two users to be friends, for example sending a direct message.
     */
    NOT_FRIENDS("not_friends"),

    /**
     * The WebSocket operation is not supported by this server version.
     */
    UNSUPPORTED_OPERATION("unsupported_operation"),

    /**
     * The file is larger than the server's limit for a single attachment.
     */
    FILE_TOO_LARGE("file_too_large"),

    /**
     * The user's active attachments would exceed the storage quota.
     */
    QUOTA_EXCEEDED("quota_exceeded"),

    /**
     * The server has not enough free disk space for uploads right now.
     */
    STORAGE_FULL("storage_full"),

    /**
     * The file type is not allowed, for example executables.
     */
    FILE_TYPE_BLOCKED("file_type_blocked"),

    /**
     * The attachment expired or was deleted.
     */
    ATTACHMENT_GONE("attachment_gone"),

    /**
     * An unexpected error occurred on the server.
     */
    INTERNAL_ERROR("internal_error"),

    /**
     * Placeholder for codes that this protocol version does not know yet.
     */
    UNKNOWN("unknown");

    /**
     * Wire representation of the code.
     */
    private final String code;

    /**
     * Creates an error code.
     *
     * @param code wire representation of the code
     */
    ErrorCode(String code) {
        this.code = code;
    }

    /**
     * Returns the wire representation of this code.
     *
     * @return the code as sent in problem responses
     */
    @JsonValue
    public String code() {
        return code;
    }

    /**
     * Resolves a wire representation to an error code.
     *
     * @param code the code as received, may be {@code null}
     * @return the matching error code, or {@link #UNKNOWN} if the code is not known
     */
    @JsonCreator
    public static ErrorCode fromCode(String code) {
        for (ErrorCode value : values()) {
            if (value.code.equals(code)) {
                return value;
            }
        }
        return UNKNOWN;
    }
}
