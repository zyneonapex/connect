package com.zyneonstudios.apex.connect.server.db;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * Converts between {@link Instant} and PostgreSQL {@code timestamptz} values.
 */
public final class SqlTime {

    /**
     * Prevents instantiation of this utility class.
     */
    private SqlTime() {
    }

    /**
     * Converts an instant into a JDBC parameter value.
     *
     * @param instant the instant, may be {@code null}
     * @return the value as UTC offset date time, or {@code null}
     */
    public static OffsetDateTime toSql(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    /**
     * Reads a {@code timestamptz} column as an instant.
     *
     * @param resultSet result set positioned on a row
     * @param column    column name
     * @return the instant, or {@code null} if the column is {@code NULL}
     * @throws SQLException if the column cannot be read
     */
    public static Instant read(ResultSet resultSet, String column) throws SQLException {
        OffsetDateTime value = resultSet.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
