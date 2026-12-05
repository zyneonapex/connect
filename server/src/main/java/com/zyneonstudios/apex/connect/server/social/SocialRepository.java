package com.zyneonstudios.apex.connect.server.social;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.protocol.social.BlockedUser;
import com.zyneonstudios.apex.connect.protocol.user.PrivacyVisibility;
import com.zyneonstudios.apex.connect.protocol.user.UserProfile;
import com.zyneonstudios.apex.connect.protocol.user.UserRole;
import com.zyneonstudios.apex.connect.server.db.SqlTime;

/**
 * Database access for friendships and blocks. Read methods are public because chat, presence and
 * moderation check relationships too.
 */
@Repository
public class SocialRepository {

    /**
     * Columns of {@code friendships}.
     */
    private static final String FRIENDSHIP_COLUMNS =
            "user_low, user_high, requested_by, status, created_at, accepted_at";

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC client for the Apex database
     */
    SocialRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Checks whether two users are accepted friends.
     *
     * @param a one user
     * @param b the other user
     * @return {@code true} if they are friends
     */
    public boolean areFriends(UUID a, UUID b) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM friendships
                                       WHERE user_low = :low AND user_high = :high AND status = 'accepted')
                        """)
                .param("low", low(a, b))
                .param("high", high(a, b))
                .query(Boolean.class)
                .single();
    }

    /**
     * Checks whether either user blocked the other.
     *
     * @param a one user
     * @param b the other user
     * @return {@code true} if there is a block in either direction
     */
    public boolean blockedEitherWay(UUID a, UUID b) {
        return jdbc.sql("""
                        SELECT EXISTS (SELECT 1 FROM blocks
                                       WHERE (blocker_id = :a AND blocked_id = :b)
                                          OR (blocker_id = :b AND blocked_id = :a))
                        """)
                .param("a", a)
                .param("b", b)
                .query(Boolean.class)
                .single();
    }

    /**
     * Lists the accepted friends of a user.
     *
     * @param userId the user
     * @return ids of the friends
     */
    public List<UUID> friendIds(UUID userId) {
        return jdbc.sql("""
                        SELECT CASE WHEN user_low = :user THEN user_high ELSE user_low END
                        FROM friendships
                        WHERE (user_low = :user OR user_high = :user) AND status = 'accepted'
                        """)
                .param("user", userId)
                .query(UUID.class)
                .list();
    }

    /**
     * Finds the friendship or request between two users and locks it.
     *
     * @param a one user
     * @param b the other user
     * @return the row, or empty if there is none
     */
    Optional<Friendship> findForUpdate(UUID a, UUID b) {
        return jdbc.sql("SELECT " + FRIENDSHIP_COLUMNS
                        + " FROM friendships WHERE user_low = :low AND user_high = :high FOR UPDATE")
                .param("low", low(a, b))
                .param("high", high(a, b))
                .query(SocialRepository::mapFriendship)
                .optional();
    }

    /**
     * Stores a pending request unless a row for the pair already exists.
     *
     * @param from sender
     * @param to   receiver
     * @param now  time of the request
     * @return {@code true} if the request was stored
     */
    boolean insertRequest(UUID from, UUID to, Instant now) {
        return jdbc.sql("""
                        INSERT INTO friendships (user_low, user_high, requested_by, status, created_at)
                        VALUES (:low, :high, :from, 'pending', :now)
                        ON CONFLICT DO NOTHING
                        """)
                .param("low", low(from, to))
                .param("high", high(from, to))
                .param("from", from)
                .param("now", SqlTime.toSql(now))
                .update() == 1;
    }

    /**
     * Accepts a pending request.
     *
     * @param a   one user
     * @param b   the other user
     * @param now time of acceptance
     * @return the accepted friendship, or empty if there was no pending request
     */
    Optional<Friendship> accept(UUID a, UUID b, Instant now) {
        return jdbc.sql("UPDATE friendships SET status = 'accepted', accepted_at = :now "
                        + "WHERE user_low = :low AND user_high = :high AND status = 'pending' RETURNING "
                        + FRIENDSHIP_COLUMNS)
                .param("low", low(a, b))
                .param("high", high(a, b))
                .param("now", SqlTime.toSql(now))
                .query(SocialRepository::mapFriendship)
                .optional();
    }

    /**
     * Deletes the friendship or request between two users.
     *
     * @param a one user
     * @param b the other user
     * @return the deleted row, or empty if there was none
     */
    Optional<Friendship> delete(UUID a, UUID b) {
        return jdbc.sql("DELETE FROM friendships WHERE user_low = :low AND user_high = :high RETURNING "
                        + FRIENDSHIP_COLUMNS)
                .param("low", low(a, b))
                .param("high", high(a, b))
                .query(SocialRepository::mapFriendship)
                .optional();
    }

    /**
     * Lists all friendships and pending requests of a user with the other user's profile.
     *
     * @param userId the user
     * @return the relations, friends ordered by name
     */
    List<Relation> relations(UUID userId) {
        return relations(userId, null);
    }

    /**
     * Loads one relation from the point of view of a user.
     *
     * @param userId  the viewing user
     * @param otherId the other user
     * @return the relation, or empty if there is none
     */
    Optional<Relation> relation(UUID userId, UUID otherId) {
        return relations(userId, otherId).stream().findFirst();
    }

    /**
     * Lists relations of a user, optionally only the one with another user.
     *
     * @param userId  the viewing user
     * @param otherId the other user, or {@code null} for all
     * @return the relations, ordered by the other user's name
     */
    private List<Relation> relations(UUID userId, UUID otherId) {
        return jdbc.sql("""
                        SELECT u.id, u.name, u.role, u.presence_visibility,
                               f.status, f.requested_by, f.created_at, f.accepted_at
                        FROM friendships f
                        JOIN users u ON u.id = CASE WHEN f.user_low = :user THEN f.user_high ELSE f.user_low END
                        WHERE (f.user_low = :user OR f.user_high = :user)
                          AND (CAST(:other AS uuid) IS NULL OR u.id = CAST(:other AS uuid))
                        ORDER BY lower(u.name)
                        """)
                .param("user", userId)
                .param("other", otherId)
                .query((rs, rowNum) -> new Relation(
                        profile(rs),
                        PrivacyVisibility.fromCode(rs.getString("presence_visibility")),
                        "accepted".equals(rs.getString("status")),
                        !userId.equals(rs.getObject("requested_by", UUID.class)),
                        SqlTime.read(rs, "created_at"),
                        SqlTime.read(rs, "accepted_at")))
                .list();
    }

    /**
     * Stores a block unless it exists.
     *
     * @param blocker the blocking user
     * @param blocked the blocked user
     * @param now     time of the block
     * @return {@code true} if the block is new
     */
    boolean insertBlock(UUID blocker, UUID blocked, Instant now) {
        return jdbc.sql("""
                        INSERT INTO blocks (blocker_id, blocked_id, created_at) VALUES (:blocker, :blocked, :now)
                        ON CONFLICT DO NOTHING
                        """)
                .param("blocker", blocker)
                .param("blocked", blocked)
                .param("now", SqlTime.toSql(now))
                .update() == 1;
    }

    /**
     * Removes a block.
     *
     * @param blocker the blocking user
     * @param blocked the blocked user
     * @return {@code true} if a block existed
     */
    boolean deleteBlock(UUID blocker, UUID blocked) {
        return jdbc.sql("DELETE FROM blocks WHERE blocker_id = :blocker AND blocked_id = :blocked")
                .param("blocker", blocker)
                .param("blocked", blocked)
                .update() == 1;
    }

    /**
     * Lists the users a user blocked.
     *
     * @param blocker the blocking user
     * @return the blocked users, newest first
     */
    public List<BlockedUser> blocks(UUID blocker) {
        return jdbc.sql("""
                        SELECT u.id, u.name, u.role, b.created_at
                        FROM blocks b JOIN users u ON u.id = b.blocked_id
                        WHERE b.blocker_id = :blocker
                        ORDER BY b.created_at DESC
                        """)
                .param("blocker", blocker)
                .query((rs, rowNum) -> new BlockedUser(profile(rs), SqlTime.read(rs, "created_at")))
                .list();
    }

    /**
     * Reads the profile columns {@code id}, {@code name} and {@code role}.
     *
     * @param rs result set positioned on a row
     * @return the profile
     * @throws SQLException if a column cannot be read
     */
    static UserProfile profile(ResultSet rs) throws SQLException {
        return new UserProfile(rs.getObject("id", UUID.class), rs.getString("name"),
                UserRole.fromCode(rs.getString("role")));
    }

    /**
     * Maps a row of {@code friendships}.
     *
     * @param rs     result set positioned on a row
     * @param rowNum number of the row
     * @return the friendship
     * @throws SQLException if a column cannot be read
     */
    private static Friendship mapFriendship(ResultSet rs, int rowNum) throws SQLException {
        return new Friendship(
                rs.getObject("user_low", UUID.class),
                rs.getObject("user_high", UUID.class),
                rs.getObject("requested_by", UUID.class),
                "accepted".equals(rs.getString("status")),
                SqlTime.read(rs, "created_at"),
                SqlTime.read(rs, "accepted_at"));
    }

    /**
     * Returns the smaller of two user ids in PostgreSQL's {@code uuid} order.
     *
     * @param a one user
     * @param b the other user
     * @return the smaller id
     */
    public static UUID low(UUID a, UUID b) {
        return compare(a, b) <= 0 ? a : b;
    }

    /**
     * Returns the larger of two user ids in PostgreSQL's {@code uuid} order.
     *
     * @param a one user
     * @param b the other user
     * @return the larger id
     */
    public static UUID high(UUID a, UUID b) {
        return compare(a, b) <= 0 ? b : a;
    }

    /**
     * Compares two UUIDs like PostgreSQL does: as unsigned bytes. {@link UUID#compareTo} compares
     * signed longs and would disagree with the {@code user_low < user_high} constraint.
     *
     * @param a one id
     * @param b the other id
     * @return negative, zero or positive
     */
    static int compare(UUID a, UUID b) {
        int high = Long.compareUnsigned(a.getMostSignificantBits(), b.getMostSignificantBits());
        return high != 0 ? high : Long.compareUnsigned(a.getLeastSignificantBits(), b.getLeastSignificantBits());
    }
}
