package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.OrderIds;
import bg.tues.miniex.engine.OrderId;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;

/** Взима номерата от брояча на таблицата orders, затова са различни и между отделните игри. */
final class JdbcOrderIds implements OrderIds {

    private static final String NEXT_ID = "SELECT nextval(pg_get_serial_sequence('orders', 'id'))";

    private final DataSource dataSource;

    JdbcOrderIds(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public OrderId next() {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(NEXT_ID);
             ResultSet row = statement.executeQuery()) {
            row.next();
            return new OrderId(row.getLong(1));
        } catch (SQLException e) {
            throw new DatabaseException("cannot get an order id", e);
        }
    }
}
