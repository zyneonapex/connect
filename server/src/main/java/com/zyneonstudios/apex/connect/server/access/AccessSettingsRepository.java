package com.zyneonstudios.apex.connect.server.access;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.zyneonstudios.apex.connect.protocol.access.AccessMode;
import com.zyneonstudios.apex.connect.protocol.access.AccessModeSetting;
import com.zyneonstudios.apex.connect.server.db.SqlTime;

/**
 * Stores the access mode in {@code server_settings}.
 */
@Repository
class AccessSettingsRepository {

    /**
     * Settings key of the access mode.
     */
    private static final String KEY = "access.mode";

    /**
     * JDBC client for the Apex database.
     */
    private final JdbcClient jdbc;

    /**
     * Creates the repository.
     *
     * @param jdbc JDBC client for the Apex database
     */
    AccessSettingsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Reads the stored access mode.
     *
     * @return the stored setting, or empty if none was stored yet
     */
    Optional<AccessModeSetting> read() {
        return jdbc.sql("SELECT value #>> '{}' AS mode, updated_at, updated_by FROM server_settings WHERE key = :key")
                .param("key", KEY)
                .query((rs, rowNum) -> new AccessModeSetting(
                        AccessMode.fromCode(rs.getString("mode")),
                        SqlTime.read(rs, "updated_at"),
                        rs.getObject("updated_by", UUID.class)))
                .optional();
    }

    /**
     * Stores the access mode.
     *
     * @param mode      the new mode
     * @param updatedBy admin who changed it
     * @param now       time of the change
     */
    void write(AccessMode mode, UUID updatedBy, Instant now) {
        jdbc.sql("""
                        INSERT INTO server_settings (key, value, updated_at, updated_by)
                        VALUES (:key, to_jsonb(CAST(:mode AS text)), :now, :updatedBy)
                        ON CONFLICT (key) DO UPDATE SET
                            value = EXCLUDED.value, updated_at = EXCLUDED.updated_at, updated_by = EXCLUDED.updated_by
                        """)
                .param("key", KEY)
                .param("mode", mode.code())
                .param("now", SqlTime.toSql(now))
                .param("updatedBy", updatedBy)
                .update();
    }
}
