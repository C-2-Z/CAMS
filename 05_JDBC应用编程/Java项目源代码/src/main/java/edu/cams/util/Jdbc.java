package edu.cams.util;

import java.sql.*;
import java.util.*;

/** Each call owns its statements/results; transaction connections belong to the caller. */
public final class Jdbc {
    private Jdbc() { }

    public static int update(Connection connection, String sql, Object... args) throws SQLException {
        try (PreparedStatement statement = prepare(connection, sql, args)) {
            return statement.executeUpdate();
        }
    }

    public static List<Map<String, Object>> query(Connection connection, String sql, Object... args)
            throws SQLException {
        try (PreparedStatement statement = prepare(connection, sql, args);
             ResultSet result = statement.executeQuery()) {
            List<Map<String, Object>> rows = new ArrayList<>();
            ResultSetMetaData meta = result.getMetaData();
            while (result.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    row.put(meta.getColumnLabel(i), result.getObject(i));
                }
                rows.add(row);
            }
            return rows;
        }
    }

    private static PreparedStatement prepare(Connection connection, String sql, Object[] args)
            throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        try {
            for (int i = 0; i < args.length; i++) statement.setObject(i + 1, args[i]);
            return statement;
        } catch (SQLException | RuntimeException e) {
            try { statement.close(); } catch (SQLException close) { e.addSuppressed(close); }
            throw e;
        }
    }
}
