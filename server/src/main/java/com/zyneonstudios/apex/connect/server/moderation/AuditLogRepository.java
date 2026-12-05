package com.zyneonstudios.apex.connect.server.moderation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.protocol.moderation.AuditEntry;
import com.zyneonstudios.apex.connect.server.db.SqlTime;

import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

/**
 * Database access for the audit log.
 */
@Repository
class AuditLogRepository {

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * JSON mapper for the details column.
     */
    private final JsonMapper jsonMapper;

    /**
     * Type of the details map.
     */
    private final JavaType detailsType;

    /**
     * Creates the repository.
     *
     * @param jdbc       JDBC client for the Apex database
     * @param jsonMapper JSON mapper for the details column
     */
    AuditLogRepository(JdbcClient jdbc, JsonMapper jsonMapper) {
        this.jdbc = jdbc;
        this.jsonMapper = jsonMapper;
        this.detailsType = jsonMapper.getTypeFactory().constructMapType(Map.class, String.class, Object.class);
    }

    /**
     * Inserts an entry.
     *
     * @param actorId    acting user, may be {@code null}
     * @param action     action name
     * @param targetType kind of the target, may be {@code null}
     * @param targetId   id of the target, may be {@code null}
     * @param details    action-specific details, may be {@code null}
     * @param now        time of the action
     */
    void insert(UUID actorId, String action, String targetType, String targetId, Map<String, ?> details,
                Instant now) {
        jdbc.sql("""
                        INSERT INTO audit_log (actor_id, action, target_type, target_id, details, created_at)
                        VALUES (:actorId, :action, :targetType, :targetId, CAST(:details AS jsonb), :now)
                        """)
                .param("actorId", actorId)
                .param("action", action)
                .param("targetType", targetType)
                .param("targetId", targetId)
                .param("details", jsonMapper.writeValueAsString(details == null ? Map.of() : details))
                .param("now", SqlTime.toSql(now))
                .update();
    }

    /**
     * Reads entries, newest first.
     *
     * @param before only entries with a smaller id, or {@code null} for the newest entries
     * @param limit  maximum number of entries
     * @return the entries
     */
    List<AuditEntry> findPage(UUID before, int limit) {
        return jdbc.sql("""
                        SELECT id, actor_id, action, target_type, target_id, details::text AS details, created_at
                        FROM audit_log
                        WHERE (CAST(:before AS uuid) IS NULL OR id < CAST(:before AS uuid))
                        ORDER BY id DESC
                        LIMIT :limit
                        """)
                .param("before", before)
                .param("limit", limit)
                .query(this::map)
                .list();
    }

    /**
     * Deletes entries older than a point in time.
     *
     * @param cutoff entries created before this time are deleted
     * @return number of deleted entries
     */
    int deleteOlderThan(Instant cutoff) {
        return jdbc.sql("DELETE FROM audit_log WHERE created_at < :cutoff")
                .param("cutoff", SqlTime.toSql(cutoff))
                .update();
    }

    /**
     * Maps a result row to an entry.
     *
     * @param rs     result set positioned on a row
     * @param rowNum number of the row
     * @return the entry
     * @throws SQLException if a column cannot be read
     */
    private AuditEntry map(ResultSet rs, int rowNum) throws SQLException {
        return new AuditEntry(
                rs.getObject("id", UUID.class),
                rs.getObject("actor_id", UUID.class),
                rs.getString("action"),
                rs.getString("target_type"),
                rs.getString("target_id"),
                jsonMapper.readValue(rs.getString("details"), detailsType),
                SqlTime.read(rs, "created_at"));
    }
}
