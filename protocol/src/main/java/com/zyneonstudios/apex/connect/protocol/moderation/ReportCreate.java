package com.zyneonstudios.apex.connect.protocol.moderation;

import java.util.List;
import java.util.UUID;

/**
 * Reports a user ({@code POST /v1/reports}).
 *
 * @param userId         Minecraft UUID of the reported user
 * @param reason         reason of the report
 * @param comment        optional explanation, at most 1000 characters
 * @param conversationId optional conversation of the reporter in which the reported messages were sent
 * @param messageIds     optional ids of reported messages in that conversation, at most 20
 */
public record ReportCreate(
        UUID userId,
        ReportReason reason,
        String comment,
        UUID conversationId,
        List<UUID> messageIds) {
}
