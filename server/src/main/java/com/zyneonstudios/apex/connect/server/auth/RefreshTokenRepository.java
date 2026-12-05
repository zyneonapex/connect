package com.zyneonstudios.apex.connect.server.auth;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.server.db.SqlTime;

/**
 * Database access for refresh tokens.
 */
@Repository
class RefreshTokenRepository {

    /**
     * Columns selected for {@link RefreshTokenRecord}.
     */
    private static final String COLUMNS =
            "id, user_id, family_id, client_id, device_name, created_at, expires_at, rotated_at, revoked_at";

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC client for the Apex database
     */
    RefreshTokenRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Stores a new refresh token.
     *
     * @param userId     owner of the token
     * @param familyId   session the token belongs to
     * @param tokenHash  SHA-256 hash of the token
     * @param clientId   client application of the session
     * @param deviceName device name of the session, may be {@code null}
     * @param now        time the token is issued
     * @param expiresAt  expiry of the token
     */
    void insert(UUID userId, UUID familyId, byte[] tokenHash, String clientId, String deviceName,
                Instant now, Instant expiresAt) {
        jdbc.sql("""
                        INSERT INTO refresh_tokens
                            (user_id, family_id, token_hash, client_id, device_name, created_at, expires_at)
                        VALUES (:userId, :familyId, :tokenHash, :clientId, :deviceName, :now, :expiresAt)
                        """)
                .param("userId", userId)
                .param("familyId", familyId)
                .param("tokenHash", tokenHash)
                .param("clientId", clientId)
                .param("deviceName", deviceName)
                .param("now", SqlTime.toSql(now))
                .param("expiresAt", SqlTime.toSql(expiresAt))
                .update();
    }

    /**
     * Finds a token by its hash and locks the row for the rest of the transaction.
     *
     * @param tokenHash SHA-256 hash of the token
     * @return the token, or empty if it is unknown
     */
    Optional<RefreshTokenRecord> findByHashForUpdate(byte[] tokenHash) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM refresh_tokens WHERE token_hash = :tokenHash FOR UPDATE")
                .param("tokenHash", tokenHash)
                .query(RefreshTokenRepository::map)
                .optional();
    }

    /**
     * Marks a token as exchanged, if it is still neither rotated nor revoked.
     *
     * @param id  id of the token row
     * @param now time of the exchange
     * @return {@code true} if the token was marked, {@code false} if it was already used or revoked
     */
    boolean markRotated(UUID id, Instant now) {
        return jdbc.sql("""
                        UPDATE refresh_tokens SET rotated_at = :now, last_used_at = :now
                        WHERE id = :id AND rotated_at IS NULL AND revoked_at IS NULL
                        """)
                .param("id", id)
                .param("now", SqlTime.toSql(now))
                .update() == 1;
    }

    /**
     * Revokes all tokens of a session.
     *
     * @param familyId id of the session
     * @param now      time of the revocation
     * @return number of revoked tokens
     */
    int revokeFamily(UUID familyId, Instant now) {
        return jdbc.sql("UPDATE refresh_tokens SET revoked_at = :now WHERE family_id = :familyId AND revoked_at IS NULL")
                .param("familyId", familyId)
                .param("now", SqlTime.toSql(now))
                .update();
    }

    /**
     * Revokes all tokens of a session if it belongs to the given user.
     *
     * @param userId   expected owner of the session
     * @param familyId id of the session
     * @param now      time of the revocation
     * @return number of revoked tokens
     */
    int revokeFamilyOfUser(UUID userId, UUID familyId, Instant now) {
        return jdbc.sql("""
                        UPDATE refresh_tokens SET revoked_at = :now
                        WHERE user_id = :userId AND family_id = :familyId AND revoked_at IS NULL
                        """)
                .param("userId", userId)
                .param("familyId", familyId)
                .param("now", SqlTime.toSql(now))
                .update();
    }

    /**
     * Revokes all tokens of a user.
     *
     * @param userId owner of the tokens
     * @param now    time of the revocation
     * @return number of revoked tokens
     */
    int revokeAllOfUser(UUID userId, Instant now) {
        return jdbc.sql("UPDATE refresh_tokens SET revoked_at = :now WHERE user_id = :userId AND revoked_at IS NULL")
                .param("userId", userId)
                .param("now", SqlTime.toSql(now))
                .update();
    }

    /**
     * Lists the active sessions of a user.
     *
     * @param userId owner of the sessions
     * @param now    current time, tokens expiring before it are ignored
     * @return the sessions, newest login first
     */
    List<ActiveSession> findActiveSessions(UUID userId, Instant now) {
        return jdbc.sql("""
                        SELECT t.family_id, t.client_id, t.device_name, t.created_at AS refreshed_at,
                               (SELECT min(f.created_at) FROM refresh_tokens f WHERE f.family_id = t.family_id)
                                   AS session_created_at
                        FROM refresh_tokens t
                        WHERE t.user_id = :userId
                          AND t.rotated_at IS NULL
                          AND t.revoked_at IS NULL
                          AND t.expires_at > :now
                        ORDER BY session_created_at DESC
                        """)
                .param("userId", userId)
                .param("now", SqlTime.toSql(now))
                .query((rs, rowNum) -> new ActiveSession(
                        rs.getObject("family_id", UUID.class),
                        rs.getString("client_id"),
                        rs.getString("device_name"),
                        SqlTime.read(rs, "session_created_at"),
                        SqlTime.read(rs, "refreshed_at")))
                .list();
    }

    /**
     * Deletes tokens that are no longer needed, neither for sessions nor for reuse detection.
     *
     * @param expiredBefore tokens that expired before this time are deleted
     * @param retiredBefore rotated or revoked tokens retired before this time are deleted
     * @return number of deleted tokens
     */
    int deleteStale(Instant expiredBefore, Instant retiredBefore) {
        return jdbc.sql("""
                        DELETE FROM refresh_tokens
                        WHERE expires_at < :expiredBefore
                           OR revoked_at < :retiredBefore
                           OR rotated_at < :retiredBefore
                        """)
                .param("expiredBefore", SqlTime.toSql(expiredBefore))
                .param("retiredBefore", SqlTime.toSql(retiredBefore))
                .update();
    }

    /**
     * Maps a result row to a token record.
     *
     * @param rs     result set positioned on a row
     * @param rowNum number of the row
     * @return the token record
     * @throws SQLException if a column cannot be read
     */
    private static RefreshTokenRecord map(ResultSet rs, int rowNum) throws SQLException {
        return new RefreshTokenRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getObject("family_id", UUID.class),
                rs.getString("client_id"),
                rs.getString("device_name"),
                SqlTime.read(rs, "created_at"),
                SqlTime.read(rs, "expires_at"),
                SqlTime.read(rs, "rotated_at"),
                SqlTime.read(rs, "revoked_at"));
    }
}
