package com.zyneonstudios.apex.connect.protocol.realtime;

/**
 * Data of the client operation {@code auth.renew}: a new access token for the connection. It
 * must belong to the same session.
 *
 * @param accessToken the new access token
 */
public record AuthRenew(String accessToken) {
}
