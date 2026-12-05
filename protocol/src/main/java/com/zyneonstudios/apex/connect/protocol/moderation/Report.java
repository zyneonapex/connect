package com.zyneonstudios.apex.connect.protocol.moderation;

import java.time.Instant;
import java.util.UUID;

/**
 * A report as seen by moderators.
 *
 * @param id             id of the report
 * @param reporterId     reporting user, {@code null} for automatic reports or deleted accounts
 * @param reportedUserId reported user, {@code null} if the account was deleted
 * @param conversationId conversation of the reported messages, or {@code null}
 * @param reason         reason of the report
 * @param comment        explanation of the reporter, or {@code null}
 * @param status         processing status
 * @param createdAt      time the report was created
 * @param resolvedAt     time the report was resolved or dismissed, or {@code null}
 * @param resolvedBy     moderator who handled the report, or {@code null}
 * @param resolutionNote note of the moderator, or {@code null}
 * @param evidence       snapshot taken at report time
 */
public record Report(
        UUID id,
        UUID reporterId,
        UUID reportedUserId,
        UUID conversationId,
        ReportReason reason,
        String comment,
        ReportStatus status,
        Instant createdAt,
        Instant resolvedAt,
        UUID resolvedBy,
        String resolutionNote,
        ReportEvidence evidence) {
}
