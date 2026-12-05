package com.zyneonstudios.apex.connect.protocol.realtime;

/**
 * Data of the {@code session.revoked} event, sent right before the server closes the
 * connection with {@link CloseCodes#SESSION_REVOKED}. The client signs out and deletes its refresh
 * token.
 *
 * @param reason machine-readable reason, for example {@code revoked} or {@code banned}
 */
public record SessionRevoked(String reason) {
}
