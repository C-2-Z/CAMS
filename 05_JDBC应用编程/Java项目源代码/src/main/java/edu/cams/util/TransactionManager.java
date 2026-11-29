package edu.cams.util;

import java.sql.Connection;
import java.sql.SQLException;

public final class TransactionManager {
    private final ConnectionFactory connections;

    public TransactionManager(ConnectionFactory connections) {
        this.connections = connections;
    }

    @FunctionalInterface
    public interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    public <T> T execute(Work<T> work) throws SQLException {
        try (Connection connection = connections.open()) {
            boolean oldAutoCommit = connection.getAutoCommit();
            int oldIsolation = connection.getTransactionIsolation();
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            Throwable failure = null;
            boolean ended = false;
            try {
                T result = work.run(connection);
                connection.commit();
                ended = true;
                return result;
            } catch (SQLException | RuntimeException | Error e) {
                failure = e;
                try {
                    connection.rollback();
                    ended = true;
                } catch (SQLException rollback) {
                    e.addSuppressed(rollback);
                }
                throw e;
            } finally {
                // If rollback failed, close the connection directly. setAutoCommit(true) could commit it.
                if (ended) {
                    try {
                        connection.setTransactionIsolation(oldIsolation);
                        connection.setAutoCommit(oldAutoCommit);
                    } catch (SQLException restore) {
                        if (failure != null) failure.addSuppressed(restore);
                        else throw restore;
                    }
                }
            }
        }
    }
}
