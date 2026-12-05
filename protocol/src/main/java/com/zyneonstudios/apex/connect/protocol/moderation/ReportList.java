package com.zyneonstudios.apex.connect.protocol.moderation;

import java.util.List;

/**
 * Reports for moderators ({@code GET /v1/mod/reports}), oldest first.
 *
 * @param reports the reports
 */
public record ReportList(List<Report> reports) {
}
