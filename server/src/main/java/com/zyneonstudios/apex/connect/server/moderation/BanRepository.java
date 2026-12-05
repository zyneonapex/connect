package com.zyneonstudios.apex.connect.server.moderation;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.protocol.moderation.Ban;
import com.zyneonstudios.apex.connect.server.db.SqlTime;

/**
 * Database access for bans.
 */
@Repository
class BanRepository {

    /**
     * Columns selected for {@link Ban}, followed by the {@code active} flag computed for {@code :now}.
     */
    private static final String COLUMNS = """
            id, user_id, reason, created_at, expires_at, issued_by, lifted_at, lifted_by, lift_reason,
            (lifted_at IS NULL AND (expires_at IS NULL OR expires_at > :now)) AS active
            """;

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC client for the Apex database
     */
    BanRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stores a new ban.
     *
     * @param userId    banned account
     * @param reason    reason of the ban
     * @param expiresAt end of a temporary ban, or {@code null}
     * @param issuedBy  moderator who issued the ban
     * @param now       time of the ban
     * @return the stored ban
     */
    Ban insert(UUID userId, String reason, Instant expiresAt, UUID issuedBy, Instant now) {
        return jdbc.sql("INSERT INTO bans (user_id, reason, created_at, expires_at, issued_by) "
                        + "VALUES (:userId, :reason, :now, :expiresAt, :issuedBy) RETURNING " + COLUMNS)
                .param("userId", userId)
                .param("reason", reason)
                .param("now", SqlTime.toSql(now))
                .param("expiresAt", SqlTime.toSql(expiresAt))
                .param("issuedBy", issuedBy)
                .query(BanRepository::map)
                .single();
    }

    /**
     * Finds a ban by id.
     *
     * @param id  id of the ban
     * @param now current time, for the {@code active} flag
     * @return the ban, or empty if there is none
     */
    Optional<Ban> findById(UUID id, Instant now) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM bans WHERE id = :id")
                .param("id", id)
                .param("now", SqlTime.toSql(now))
                .query(BanRepository::map)
                .optional();
    }

    /**
     * Finds the ban that currently applies to an account. Permanent bans win over temporary ones,
     * longer temporary bans over shorter ones.
     *
     * @param userId the account
     * @param now    current time
     * @return the applying ban, or empty if the account is not banned
     */
    Optional<Ban> findActive(UUID userId, Instant now) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM bans
                        WHERE user_id = :userId
                          AND lifted_at IS NULL
                          AND (expires_at IS NULL OR expires_at > :now)
                        ORDER BY expires_at DESC NULLS FIRST
                        LIMIT 1
                        """)
                .param("userId", userId)
                .param("now", SqlTime.toSql(now))
                .query(BanRepository::map)
                .optional();
    }

    /**
     * Lists all bans of an account.
     *
     * @param userId the account
     * @param now    current time, for the {@code active} flag
     * @return the bans, newest first
     */
    List<Ban> findByUser(UUID userId, Instant now) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM bans WHERE user_id = :userId ORDER BY created_at DESC")
                .param("userId", userId)
                .param("now", SqlTime.toSql(now))
                .query(BanRepository::map)
                .list();
    }

    /**
     * Lists all bans that currently apply.
     *
     * @param now   current time
     * @param limit maximum number of bans
     * @return the bans, newest first
     */
    List<Ban> findAllActive(Instant now, int limit) {
        return jdbc.sql("SELECT " + COLUMNS + """
                         FROM bans
                        WHERE lifted_at IS NULL
                          AND (expires_at IS NULL OR expires_at > :now)
                        ORDER BY created_at DESC
                        LIMIT :limit
                        """)
                .param("now", SqlTime.toSql(now))
                .param("limit", limit)
                .query(BanRepository::map)
                .list();
    }

    /**
     * Lifts a ban that has not been lifted yet.
     *
     * @param id       id of the ban
     * @param liftedBy moderator who lifts the ban
     * @param reason   reason for lifting, may be {@code null}
     * @param now      time of lifting
     * @return {@code true} if the ban was lifted, {@code false} if it was already lifted
     */
    boolean lift(UUID id, UUID liftedBy, String reason, Instant now) {
        return jdbc.sql("""
                        UPDATE bans SET lifted_at = :now, lifted_by = :liftedBy, lift_reason = :reason
                        WHERE id = :id AND lifted_at IS NULL
                        """)
                .param("id", id)
                .param("liftedBy", liftedBy)
                .param("reason", reason)
                .param("now", SqlTime.toSql(now))
                .update() == 1;
    }

    /**
     * Maps a result row to a ban.
     *
     * @param rs     result set positioned on a row
     * @param rowNum number of the row
     * @return the ban
     * @throws SQLException if a column cannot be read
     */
    private static Ban map(ResultSet rs, int rowNum) throws SQLException {
        return new Ban(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getString("reason"),
                SqlTime.read(rs, "created_at"),
                SqlTime.read(rs, "expires_at"),
                rs.getObject("issued_by", UUID.class),
                SqlTime.read(rs, "lifted_at"),
                rs.getObject("lifted_by", UUID.class),
                rs.getString("lift_reason"),
                rs.getBoolean("active"));
    }
}
