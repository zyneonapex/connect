package com.zyneonstudios.apex.connect.server.access;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.protocol.access.AllowlistEntry;
import com.zyneonstudios.apex.connect.server.db.SqlTime;

/**
 * Database access for the allowlist.
 */
@Repository
class AllowlistRepository {

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC client for the Apex database
     */
    AllowlistRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Checks whether an account is on the allowlist.
     *
     * @param userId Minecraft UUID
     * @return {@code true} if the account is listed
     */
    boolean contains(UUID userId) {
        return jdbc.sql("SELECT EXISTS (SELECT 1 FROM access_allowlist WHERE user_id = :userId)")
                .param("userId", userId)
                .query(Boolean.class)
                .single();
    }

    /**
     * Lists all entries.
     *
     * @return all entries, newest first
     */
    List<AllowlistEntry> findAll() {
        return jdbc.sql("SELECT user_id, note, added_at, added_by FROM access_allowlist ORDER BY added_at DESC")
                .query(AllowlistRepository::map)
                .list();
    }

    /**
     * Adds an account or updates its note.
     *
     * @param userId  Minecraft UUID
     * @param note    optional note
     * @param addedBy admin who made the change
     * @param now     time of the change, used as {@code added_at} for new entries
     * @return the entry after the change
     */
    AllowlistEntry upsert(UUID userId, String note, UUID addedBy, Instant now) {
        return jdbc.sql("""
                        INSERT INTO access_allowlist (user_id, note, added_at, added_by)
                        VALUES (:userId, :note, :now, :addedBy)
                        ON CONFLICT (user_id) DO UPDATE SET note = EXCLUDED.note
                        RETURNING user_id, note, added_at, added_by
                        """)
                .param("userId", userId)
                .param("note", note)
                .param("now", SqlTime.toSql(now))
                .param("addedBy", addedBy)
                .query(AllowlistRepository::map)
                .single();
    }

    /**
     * Removes an account.
     *
     * @param userId Minecraft UUID
     * @return {@code true} if an entry was removed
     */
    boolean delete(UUID userId) {
        return jdbc.sql("DELETE FROM access_allowlist WHERE user_id = :userId")
                .param("userId", userId)
                .update() > 0;
    }

    /**
     * Finds regular users who have an active session but are not on the allowlist.
     *
     * @param now current time
     * @return their ids
     */
    List<UUID> findSignedInUsersNotOnAllowlist(Instant now) {
        return jdbc.sql("""
                        SELECT DISTINCT t.user_id
                        FROM refresh_tokens t
                        JOIN users u ON u.id = t.user_id
                        WHERE t.revoked_at IS NULL
                          AND t.rotated_at IS NULL
                          AND t.expires_at > :now
                          AND u.role = 'user'
                          AND NOT EXISTS (SELECT 1 FROM access_allowlist a WHERE a.user_id = t.user_id)
                        """)
                .param("now", SqlTime.toSql(now))
                .query(UUID.class)
                .list();
    }

    /**
     * Maps a result row to an entry.
     *
     * @param rs     result set positioned on a row
     * @param rowNum number of the row
     * @return the entry
     * @throws SQLException if a column cannot be read
     */
    private static AllowlistEntry map(ResultSet rs, int rowNum) throws SQLException {
        return new AllowlistEntry(
                rs.getObject("user_id", UUID.class),
                rs.getString("note"),
                SqlTime.read(rs, "added_at"),
                rs.getObject("added_by", UUID.class));
    }
}
