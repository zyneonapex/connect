package com.zyneonstudios.apex.connect.server.user;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.protocol.user.FriendRequestPolicy;
import com.zyneonstudios.apex.connect.protocol.user.PrivacyVisibility;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.protocol.user.UserSettings;
import com.zyneonstudios.apex.connect.protocol.user.UserSettingsUpdate;
import com.zyneonstudios.apex.connect.server.db.SqlTime;

/**
 * Database access for users.
 */
@Repository
public class UserRepository {

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC client for the Apex database
     */
    UserRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Creates or updates a user after a verified login. A deleted account is reactivated.
     *
     * @param id   Minecraft UUID confirmed by Mojang
     * @param name Minecraft name confirmed by Mojang
     * @param now  time of the login
     * @return the user after the update
     */
    public UserRecord upsertOnLogin(UUID id, String name, Instant now) {
        return jdbc.sql("""
                        INSERT INTO users (id, name, created_at, last_login_at)
                        VALUES (:id, :name, :now, :now)
                        ON CONFLICT (id) DO UPDATE SET
                            name = EXCLUDED.name,
                            last_login_at = EXCLUDED.last_login_at,
                            status = CASE WHEN users.status = 'deleted' THEN 'active' ELSE users.status END,
                            deleted_at = CASE WHEN users.status = 'deleted' THEN NULL ELSE users.deleted_at END
                        RETURNING id, name, role, status
                        """)
                .param("id", id)
                .param("name", name)
                .param("now", SqlTime.toSql(now))
                .query(UserRepository::map)
                .single();
    }

    /**
     * Finds a user by id.
     *
     * @param id Minecraft UUID of the user
     * @return the user, or empty if there is none
     */
    public Optional<UserRecord> findById(UUID id) {
        return jdbc.sql("SELECT id, name, role, status FROM users WHERE id = :id")
                .param("id", id)
                .query(UserRepository::map)
                .optional();
    }

    /**
     * Finds an active user by Minecraft name, ignoring case. If several stored accounts carry the
     * name (after renames), the one that signed in most recently wins.
     *
     * @param name Minecraft name
     * @return the user, or empty if there is none
     */
    public Optional<UserRecord> findActiveByName(String name) {
        return jdbc.sql("""
                        SELECT id, name, role, status FROM users
                        WHERE lower(name) = lower(:name) AND status = 'active'
                        ORDER BY last_login_at DESC NULLS LAST
                        LIMIT 1
                        """)
                .param("name", name)
                .query(UserRepository::map)
                .optional();
    }

    /**
     * Loads several users at once.
     *
     * @param ids Minecraft UUIDs
     * @return the users that exist, by id
     */
    public Map<UUID, UserRecord> findAllById(Collection<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        List<UserRecord> found = jdbc.sql("SELECT id, name, role, status FROM users WHERE id = ANY(:ids)")
                .param("ids", ids.toArray(UUID[]::new))
                .query(UserRepository::map)
                .list();
        return found.stream().collect(Collectors.toMap(UserRecord::id, Function.identity()));
    }

    /**
     * Reads the privacy settings of a user.
     *
     * @param id Minecraft UUID of the user
     * @return the settings, or empty if the user does not exist
     */
    public Optional<UserSettings> findSettings(UUID id) {
        return jdbc.sql("""
                        SELECT presence_visibility, activity_visibility, friend_requests_from
                        FROM users WHERE id = :id
                        """)
                .param("id", id)
                .query((rs, rowNum) -> new UserSettings(
                        PrivacyVisibility.fromCode(rs.getString("presence_visibility")),
                        PrivacyVisibility.fromCode(rs.getString("activity_visibility")),
                        FriendRequestPolicy.fromCode(rs.getString("friend_requests_from"))))
                .optional();
    }

    /**
     * Changes the privacy settings of a user. {@code null} fields keep their value.
     *
     * @param id     Minecraft UUID of the user
     * @param update the changes
     * @return {@code true} if the user exists
     */
    public boolean updateSettings(UUID id, UserSettingsUpdate update) {
        return jdbc.sql("""
                        UPDATE users SET
                            presence_visibility = COALESCE(:presence, presence_visibility),
                            activity_visibility = COALESCE(:activity, activity_visibility),
                            friend_requests_from = COALESCE(:requests, friend_requests_from)
                        WHERE id = :id
                        """)
                .param("id", id)
                .param("presence", update.presenceVisibility() == null ? null : update.presenceVisibility().code())
                .param("activity", update.activityVisibility() == null ? null : update.activityVisibility().code())
                .param("requests", update.friendRequestsFrom() == null ? null : update.friendRequestsFrom().code())
                .update() == 1;
    }

    /**
     * Deletes a user row. Relationships, memberships and refresh tokens are removed by the database;
     * messages, attachments and reports keep their rows without the user reference.
     *
     * @param id Minecraft UUID of the user
     * @return {@code true} if the user existed
     */
    public boolean delete(UUID id) {
        return jdbc.sql("DELETE FROM users WHERE id = :id").param("id", id).update() == 1;
    }

    /**
     * Changes the role of a user.
     *
     * @param id   Minecraft UUID of the user
     * @param role the new role
     * @return {@code true} if the user exists
     */
    public boolean updateRole(UUID id, UserRole role) {
        return jdbc.sql("UPDATE users SET role = :role WHERE id = :id")
                .param("id", id)
                .param("role", role.code())
                .update() == 1;
    }

    /**
     * Maps a result row to a user record.
     *
     * @param rs     result set positioned on a row
     * @param rowNum number of the row
     * @return the user record
     * @throws SQLException if a column cannot be read
     */
    private static UserRecord map(ResultSet rs, int rowNum) throws SQLException {
        return new UserRecord(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                UserRole.fromCode(rs.getString("role")),
                UserStatus.fromCode(rs.getString("status")));
    }
}
