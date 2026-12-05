package com.zyneonstudios.apex.connect.protocol.access;

import java.time.Instant;
import java.util.UUID;

/**
 * The current access mode.
 *
 * @param mode      the access mode
 * @param changedAt time of the last change, {@code null} if the configured default is in use
 * @param changedBy admin who made the last change, {@code null} if unknown
 */
public record AccessModeSetting(AccessMode mode, Instant changedAt, UUID changedBy) {
}
