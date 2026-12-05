package com.zyneonstudios.apex.connect.protocol.realtime;

import java.time.Instant;

/**
 * Data of the {@code auth.renewed} event, the answer to a successful {@code auth.renew}.
 *
 * @param accessTokenExpiresAt expiry of the new access token
 */
public record AuthRenewed(Instant accessTokenExpiresAt) {
}
