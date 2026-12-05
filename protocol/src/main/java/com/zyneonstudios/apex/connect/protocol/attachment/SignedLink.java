package com.zyneonstudios.apex.connect.protocol.attachment;

import java.time.Instant;

/**
 * A short-lived link that loads an image attachment without an access token, for previews in
 * the frontend.
 *
 * @param path      path and query relative to the server URL
 * @param expiresAt expiry of the link
 */
public record SignedLink(String path, Instant expiresAt) {
}
