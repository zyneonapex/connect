package com.zyneonstudios.apex.connect.protocol.access;

/**
 * Adds an account to the allowlist or updates its note.
 *
 * @param note optional note for admins, at most 200 characters
 */
public record AllowlistUpdate(String note) {
}
