package com.zyneonstudios.apex.connect.server.moderation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.protocol.moderation.Report;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportEvidence;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportReason;
import com.zyneonstudios.apex.connect.protocol.moderation.ReportStatus;
import com.zyneonstudios.apex.connect.server.db.SqlTime;

import tools.jackson.databind.json.JsonMapper;

/**
 * Database access for reports.
 */
@Repository
public class ReportRepository {

    /**
     * Columns of {@code reports}, with the evidence as text.
     */
    private static final String COLUMNS = """
            id, reporter_id, reported_user_id, conversation_id, reason, comment, status, created_at, resolved_at,
            resolved_by, resolution_note, evidence::text AS evidence""";

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * JSON mapper for the evidence column.
     */
    private final JsonMapper json;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC client for the Apex database
     * @param json JSON mapper for the evidence column
     */
    ReportRepository(JdbcClient jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * Stores a report.
     *
     * @param reporterId     reporting user, or {@code null} for automatic reports
     * @param reportedUserId reported user
     * @param conversationId conversation of the reported messages, or {@code null}
     * @param reason         reason of the report
     * @param comment        explanation, or {@code null}
     * @param evidence       snapshot of the reported content
     * @param now            time of the report
     * @return id of the report
     */
    UUID insert(UUID reporterId, UUID reportedUserId, UUID conversationId, ReportReason reason, String comment,
                ReportEvidence evidence, Instant now) {
        return jdbc.sql("""
                        INSERT INTO reports (reporter_id, reported_user_id, conversation_id, reason, comment, evidence,
                                             created_at)
                        VALUES (:reporter, :reported, :conversation, :reason, :comment, CAST(:evidence AS jsonb), :now)
                        RETURNING id
                        """)
                .param("reporter", reporterId)
                .param("reported", reportedUserId)
                .param("conversation", conversationId)
                .param("reason", reason.code())
                .param("comment", comment)
                .param("evidence", json.writeValueAsString(evidence))
                .param("now", SqlTime.toSql(now))
                .query(UUID.class)
                .single();
    }

    /**
     * Lists reports with a status.
     *
     * @param status the status
     * @param limit  maximum number of reports
     * @return the reports, oldest first
     */
    List<Report> findByStatus(ReportStatus status, int limit) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM reports WHERE status = :status ORDER BY created_at LIMIT :limit")
                .param("status", status.code())
                .param("limit", limit)
                .query(this::map)
                .list();
    }

    /**
     * Finds a report.
     *
     * @param id id of the report
     * @return the report, or empty if there is none
     */
    Optional<Report> findById(UUID id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM reports WHERE id = :id")
                .param("id", id)
                .query(this::map)
                .optional();
    }

    /**
     * Lists the reports a user filed, for the data export.
     *
     * @param reporterId the reporting user
     * @return the reports, oldest first
     */
    public List<Report> findByReporter(UUID reporterId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM reports WHERE reporter_id = :reporter ORDER BY created_at")
                .param("reporter", reporterId)
                .query(this::map)
                .list();
    }

    /**
     * Closes an open report.
     *
     * @param id     id of the report
     * @param status {@code resolved} or {@code dismissed}
     * @param note   note of the moderator, or {@code null}
     * @param by     the moderator
     * @param now    time of resolution
     * @return {@code true} if the report was open
     */
    boolean resolve(UUID id, ReportStatus status, String note, UUID by, Instant now) {
        return jdbc.sql("""
                        UPDATE reports SET status = :status, resolution_note = :note, resolved_by = :by,
                                           resolved_at = :now
                        WHERE id = :id AND status = 'open'
                        """)
                .param("id", id)
                .param("status", status.code())
                .param("note", note)
                .param("by", by)
                .param("now", SqlTime.toSql(now))
                .update() == 1;
    }

    /**
     * Maps a row of {@code reports}.
     *
     * @param rs     result set positioned on a row
     * @param rowNum number of the row
     * @return the report
     * @throws SQLException if a column cannot be read
     */
    private Report map(ResultSet rs, int rowNum) throws SQLException {
        return new Report(
                rs.getObject("id", UUID.class),
                rs.getObject("reporter_id", UUID.class),
                rs.getObject("reported_user_id", UUID.class),
                rs.getObject("conversation_id", UUID.class),
                ReportReason.fromCode(rs.getString("reason")),
                rs.getString("comment"),
                ReportStatus.fromCode(rs.getString("status")),
                SqlTime.read(rs, "created_at"),
                SqlTime.read(rs, "resolved_at"),
                rs.getObject("resolved_by", UUID.class),
                rs.getString("resolution_note"),
                json.readValue(rs.getString("evidence"), ReportEvidence.class));
    }
}
