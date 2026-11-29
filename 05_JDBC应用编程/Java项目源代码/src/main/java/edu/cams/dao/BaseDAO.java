package edu.cams.dao;

import edu.cams.util.ConnectionFactory;
import edu.cams.util.Jdbc;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

abstract class BaseDAO {
    protected final ConnectionFactory connections;

    BaseDAO(ConnectionFactory connections) {
        this.connections = connections;
    }

    protected List<Map<String, Object>> query(String sql, Object... args) throws SQLException {
        try (Connection connection = connections.open()) {
            return Jdbc.query(connection, sql, args);
        }
    }

    protected int update(String sql, Object... args) throws SQLException {
        try (Connection connection = connections.open()) {
            return Jdbc.update(connection, sql, args);
        }
    }
}
