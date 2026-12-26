package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.GameId;
import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.Commission;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.LimitOrder;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.PriceBand;
import bg.tues.miniex.engine.Side;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Построява борсата на една игра в паметта от записаното в базата. */
final class GameReader {

    private static final String GAME = "SELECT commission_rate, price_band FROM games WHERE id = ?";

    private static final String LAST_PRICES = "SELECT company_id, price FROM v_last_price WHERE game_id = ?";

    private static final String PARTICIPANTS = "SELECT id, cash FROM participants WHERE game_id = ?";

    private static final String HOLDINGS = """
            SELECT participant_id, company_id, quantity FROM holdings WHERE game_id = ? AND quantity > 0
            """;

    // Редът на номерата е редът на пристигане, затова книгата се построява същата.
    private static final String WAITING_ORDERS = """
            SELECT id, participant_id, company_id, side, quantity, filled_quantity, limit_price
            FROM orders
            WHERE game_id = ? AND type = 'LIMIT' AND status IN ('OPEN', 'PARTIALLY_FILLED')
            ORDER BY id
            """;

    private final Connection connection;
    private final GameId game;

    GameReader(Connection connection, GameId game) {
        this.connection = connection;
        this.game = game;
    }

    Exchange read() throws SQLException {
        Exchange exchange = readRules();
        forEachRow(LAST_PRICES, row -> exchange.list(company(row), new Money(row.getBigDecimal("price"))));
        forEachRow(PARTICIPANTS, row -> exchange.open(
                new Account(new ParticipantId(row.getLong("id")), new Money(row.getBigDecimal("cash")))));
        forEachRow(HOLDINGS, row -> exchange.account(participant(row))
                .addShares(company(row), row.getLong("quantity")));
        forEachRow(WAITING_ORDERS, row -> exchange.restore(waitingOrder(row)));
        return exchange;
    }

    private Exchange readRules() throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(GAME)) {
            statement.setLong(1, game.value());
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalArgumentException("no game " + game.value());
                }
                return new Exchange(new Commission(row.getBigDecimal("commission_rate")),
                        new PriceBand(row.getBigDecimal("price_band")));
            }
        }
    }

    private void forEachRow(String sql, RowConsumer consumer) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, game.value());
            try (ResultSet row = statement.executeQuery()) {
                while (row.next()) {
                    consumer.accept(row);
                }
            }
        }
    }

    private static LimitOrder waitingOrder(ResultSet row) throws SQLException {
        LimitOrder order = new LimitOrder(new OrderId(row.getLong("id")), participant(row), company(row),
                Side.valueOf(row.getString("side")), row.getLong("quantity"),
                new Money(row.getBigDecimal("limit_price")));
        long filled = row.getLong("filled_quantity");
        if (filled > 0) {
            order.fill(filled);
        }
        return order;
    }

    private static ParticipantId participant(ResultSet row) throws SQLException {
        return new ParticipantId(row.getLong("participant_id"));
    }

    private static CompanyId company(ResultSet row) throws SQLException {
        return new CompanyId(row.getLong("company_id"));
    }

    @FunctionalInterface
    private interface RowConsumer {

        void accept(ResultSet row) throws SQLException;
    }
}
