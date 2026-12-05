package com.zyneonstudios.apex.connect.protocol.realtime;

import java.util.UUID;

/**
 * Frame of the WebSocket protocol in both directions.
 * <p>
 * The type of {@code data} depends on {@code type}; see {@link EventTypes#dataType(String)}.
 * Receivers ignore unknown types and unknown fields.
 *
 * @param v    protocol version
 * @param type event or operation type, {@code area.action}
 * @param id   unique id of the frame (UUIDv7 for server events), for deduplication
 * @param ref  optional correlation id; the server echoes the {@code ref} of a client operation in its
 *             answer or error
 * @param data type-specific payload, may be {@code null}
 */
public record Envelope(int v, String type, UUID id, String ref, Object data) {
}
