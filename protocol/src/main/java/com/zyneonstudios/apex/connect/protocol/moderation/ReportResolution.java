package com.zyneonstudios.apex.connect.protocol.moderation;

/**
 * Closes a report ({@code POST /v1/mod/reports/{id}/resolve}).
 *
 * @param status {@code resolved} or {@code dismissed}
 * @param note   optional note, at most 1000 characters
 */
public record ReportResolution(ReportStatus status, String note) {
}
