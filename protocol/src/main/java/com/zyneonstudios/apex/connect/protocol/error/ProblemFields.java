package com.zyneonstudios.apex.connect.protocol.error;

/**
 * Names of the Apex-specific properties in problem responses.
 */
public final class ProblemFields {

    /**
     * Property that holds the stable, machine-readable error code.
     */
    public static final String CODE = "code";

    /**
     * Property with the reason of a ban, sent with
     * {@link ErrorCode#ACCOUNT_BANNED}.
     */
    public static final String BAN_REASON = "banReason";

    /**
     * Property with the end of a temporary ban as ISO-8601 instant, sent with
     * {@link ErrorCode#ACCOUNT_BANNED}; absent for permanent bans.
     */
    public static final String BAN_EXPIRES_AT = "banExpiresAt";

    /**
     * Prevents instantiation of this constants class.
     */
    private ProblemFields() {
    }
}
