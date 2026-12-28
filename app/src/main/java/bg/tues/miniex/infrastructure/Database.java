package bg.tues.miniex.infrastructure;

import java.sql.Connection;
import java.sql.SQLException;
import javax.sql.DataSource;

/** Взима връзка към базата, пуска работата по нея и винаги я връща. */
final class Database {

    private final DataSource dataSource;

    Database(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    <T> T run(Work<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            return work.with(new Sql(connection));
        } catch (SQLException e) {
            throw new DatabaseException("query failed", e);
        }
    }

    /** Всичко или нищо: при грешка нито една от промените не остава. */
    <T> T transaction(Work<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.with(new Sql(connection));
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        } catch (SQLException e) {
            throw new DatabaseException("transaction failed", e);
        }
    }

    /** Няколко заявки, които виждат базата в един и същи миг, дори ботовете да търгуват между тях. */
    <T> T snapshot(Work<T> work) {
        try (Connection connection = dataSource.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            try {
                return work.with(new Sql(connection));
            } finally {
                connection.rollback();
            }
        } catch (SQLException e) {
            throw new DatabaseException("query failed", e);
        }
    }

    @FunctionalInterface
    interface Work<T> {

        T with(Sql sql) throws SQLException;
    }
}
