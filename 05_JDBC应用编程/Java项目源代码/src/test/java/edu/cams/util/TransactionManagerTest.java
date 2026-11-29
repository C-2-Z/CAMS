package edu.cams.util;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.sql.Connection;
import java.sql.SQLException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TransactionManagerTest {
    private Connection connection;
    private TransactionManager transactions;

    @BeforeEach void setup() throws SQLException {
        connection = mock(Connection.class);
        when(connection.getAutoCommit()).thenReturn(true);
        when(connection.getTransactionIsolation()).thenReturn(Connection.TRANSACTION_REPEATABLE_READ);
        transactions = new TransactionManager(() -> connection);
    }

    @Test void successCommitsRestoresAndCloses() throws Exception {
        assertEquals("done", transactions.execute(c -> "done"));
        var order = inOrder(connection);
        order.verify(connection).setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
        order.verify(connection).setAutoCommit(false);
        order.verify(connection).commit();
        order.verify(connection).setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
        order.verify(connection).setAutoCommit(true);
        order.verify(connection).close();
        verify(connection, never()).rollback();
    }

    @Test void databaseFailureRollsBack() throws Exception {
        SQLException failure = new SQLException("write failed");
        assertSame(failure, assertThrows(SQLException.class, () -> transactions.execute(c -> { throw failure; })));
        verify(connection).rollback();
        verify(connection, never()).commit();
        verify(connection).setAutoCommit(true);
        verify(connection).close();
    }

    @Test void businessRejectionRollsBack() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> transactions.execute(c -> {
            throw new IllegalArgumentException("full");
        }));
        verify(connection).rollback();
        verify(connection, never()).commit();
    }

    @Test void commitFailureAlsoAttemptsRollback() throws Exception {
        doThrow(new SQLException("commit failed")).when(connection).commit();
        assertThrows(SQLException.class, () -> transactions.execute(c -> null));
        verify(connection).rollback();
        verify(connection).close();
    }

    @Test void failedRollbackNeverTurnsOnAutocommit() throws Exception {
        doThrow(new SQLException("rollback failed")).when(connection).rollback();
        SQLException primary = new SQLException("write failed");
        var result = assertThrows(SQLException.class, () -> transactions.execute(c -> { throw primary; }));
        assertSame(primary, result);
        assertEquals(1, result.getSuppressed().length);
        verify(connection, never()).setAutoCommit(true);
        verify(connection).close();
    }
}
