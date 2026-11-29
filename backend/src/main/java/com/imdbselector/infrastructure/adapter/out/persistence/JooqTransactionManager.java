package com.imdbselector.infrastructure.adapter.out.persistence;

import com.imdbselector.application.port.out.TransactionPort;
import org.jooq.ConnectionProvider;
import org.jooq.Transaction;
import org.jooq.TransactionContext;
import org.jooq.TransactionProvider;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DataSourceConnectionProvider;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * ThreadLocal-bound JDBC/jOOQ transaction manager and TransactionProvider so nested
 * transactions use JDBC Savepoints instead of prematurely committing the outer connection.
 */
public final class JooqTransactionManager implements TransactionPort, TransactionProvider {
    private final DataSource dataSource;
    private final ConnectionProvider connectionProvider;
    private final ThreadLocal<Connection> activeConnection = new ThreadLocal<>();

    public JooqTransactionManager(DataSource dataSource) {
        this.dataSource = Objects.requireNonNull(dataSource);
        DataSourceConnectionProvider delegate = new DataSourceConnectionProvider(dataSource);
        this.connectionProvider = new ConnectionProvider() {
            @Override
            public Connection acquire() {
                Connection txConn = activeConnection.get();
                return txConn != null ? txConn : delegate.acquire();
            }

            @Override
            public void release(Connection connection) {
                if (activeConnection.get() != connection) {
                    delegate.release(connection);
                }
            }
        };
    }

    public ConnectionProvider connectionProvider() {
        return connectionProvider;
    }

    @Override
    public <T> T inTransaction(Supplier<T> work) {
        Connection existing = activeConnection.get();
        if (existing != null) {
            return runInSavepoint(existing, work);
        }
        try (Connection conn = dataSource.getConnection()) {
            boolean previousAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            activeConnection.set(conn);
            try {
                T result = work.get();
                conn.commit();
                return result;
            } catch (Throwable ex) {
                rollbackQuietly(conn, ex);
                throw ex;
            } finally {
                activeConnection.remove();
                restoreAutoCommit(conn, previousAutoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to execute database transaction", e);
        }
    }

    @Override
    public void begin(TransactionContext ctx) {
        Connection existing = activeConnection.get();
        if (existing != null) {
            try {
                Savepoint savepoint = existing.setSavepoint();
                ctx.transaction(new SavepointTransaction(existing, savepoint));
                return;
            } catch (SQLException e) {
                throw new DataAccessException("Failed to create transaction savepoint", e);
            }
        }
        try {
            Connection conn = dataSource.getConnection();
            boolean previousAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            activeConnection.set(conn);
            ctx.transaction(new RootTransaction(conn, previousAutoCommit));
        } catch (SQLException e) {
            throw new DataAccessException("Failed to begin database transaction", e);
        }
    }

    @Override
    public void commit(TransactionContext ctx) {
        Transaction tx = ctx.transaction();
        if (tx instanceof SavepointTransaction savepointTx) {
            try {
                savepointTx.connection().releaseSavepoint(savepointTx.savepoint());
            } catch (SQLException e) {
                throw new DataAccessException("Failed to release transaction savepoint", e);
            }
            return;
        }
        if (tx instanceof RootTransaction rootTx) {
            Connection conn = rootTx.connection();
            try {
                conn.commit();
            } catch (SQLException e) {
                throw new DataAccessException("Failed to commit database transaction", e);
            } finally {
                cleanupRootConnection(conn, rootTx.previousAutoCommit());
            }
        }
    }

    @Override
    public void rollback(TransactionContext ctx) {
        Transaction tx = ctx.transaction();
        if (tx instanceof SavepointTransaction savepointTx) {
            try {
                savepointTx.connection().rollback(savepointTx.savepoint());
            } catch (SQLException e) {
                throw new DataAccessException("Failed to rollback to transaction savepoint", e);
            }
            return;
        }
        if (tx instanceof RootTransaction rootTx) {
            Connection conn = rootTx.connection();
            try {
                conn.rollback();
            } catch (SQLException e) {
                throw new DataAccessException("Failed to rollback database transaction", e);
            } finally {
                cleanupRootConnection(conn, rootTx.previousAutoCommit());
            }
        }
    }

    private static <T> T runInSavepoint(Connection conn, Supplier<T> work) {
        Savepoint savepoint;
        try {
            savepoint = conn.setSavepoint();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to create nested transaction savepoint", e);
        }
        try {
            T result = work.get();
            try {
                conn.releaseSavepoint(savepoint);
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to release nested transaction savepoint", e);
            }
            return result;
        } catch (Throwable ex) {
            try {
                conn.rollback(savepoint);
            } catch (SQLException suppressed) {
                ex.addSuppressed(suppressed);
            }
            throw ex;
        }
    }

    private void cleanupRootConnection(Connection conn, boolean previousAutoCommit) {
        activeConnection.remove();
        restoreAutoCommit(conn, previousAutoCommit);
        try {
            conn.close();
        } catch (SQLException ignored) {
        }
    }

    private static void rollbackQuietly(Connection conn, Throwable primary) {
        try {
            conn.rollback();
        } catch (SQLException suppressed) {
            primary.addSuppressed(suppressed);
        }
    }

    private static void restoreAutoCommit(Connection conn, boolean previousAutoCommit) {
        try {
            conn.setAutoCommit(previousAutoCommit);
        } catch (SQLException ignored) {
        }
    }

    private record RootTransaction(Connection connection, boolean previousAutoCommit) implements Transaction {
    }

    private record SavepointTransaction(Connection connection, Savepoint savepoint) implements Transaction {
    }
}
