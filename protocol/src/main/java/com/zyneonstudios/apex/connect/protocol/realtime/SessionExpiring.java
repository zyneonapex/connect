package com.zyneonstudios.apex.connect.protocol.realtime;

import java.time.Instant;

/**
 * Data of the {@code session.expiring} event: the access token of the connection expires soon.
 * The client refreshes and sends {@code auth.renew}; otherwise the connection is closed with
 * {@link CloseCodes#TOKEN_EXPIRED} at {@code expiresAt}.
 *
 * @param expiresAt when the connection will be closed without a renewal
 */
public record SessionExpiring(Instant expiresAt) {
}
