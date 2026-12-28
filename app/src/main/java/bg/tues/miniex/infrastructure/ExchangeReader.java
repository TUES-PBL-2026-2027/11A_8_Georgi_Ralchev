package bg.tues.miniex.infrastructure;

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
import java.sql.ResultSet;
import java.sql.SQLException;

/** Построява борсата на една игра в паметта от записаното в базата. */
final class ExchangeReader {

    private static final String RULES = "SELECT commission_rate, price_band FROM games WHERE id = ?";

    private static final String FINISHED = "SELECT status = 'FINISHED' FROM games WHERE id = ?";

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

    private final GameRows rows;

    ExchangeReader(GameRows rows) {
        this.rows = rows;
    }

    Exchange read() throws SQLException {
        Exchange exchange = rows.game(RULES, row -> new Exchange(
                new Commission(row.getBigDecimal("commission_rate")), new PriceBand(row.getBigDecimal("price_band"))));
        for (LastPrice last : rows.list(LAST_PRICES, ExchangeReader::lastPrice)) {
            exchange.list(last.company(), last.price());
        }
        rows.list(PARTICIPANTS, ExchangeReader::account).forEach(exchange::open);
        for (Shares shares : rows.list(HOLDINGS, ExchangeReader::shares)) {
            exchange.account(shares.owner()).addShares(shares.company(), shares.quantity());
        }
        rows.list(WAITING_ORDERS, ExchangeReader::waitingOrder).forEach(exchange::restore);
        if (rows.game(FINISHED, row -> row.getBoolean(1))) {
            exchange.close();
        }
        return exchange;
    }

    private static LastPrice lastPrice(ResultSet row) throws SQLException {
        return new LastPrice(company(row), new Money(row.getBigDecimal("price")));
    }

    private static Account account(ResultSet row) throws SQLException {
        return new Account(new ParticipantId(row.getLong("id")), new Money(row.getBigDecimal("cash")));
    }

    private static Shares shares(ResultSet row) throws SQLException {
        return new Shares(participant(row), company(row), row.getLong("quantity"));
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

    private record LastPrice(CompanyId company, Money price) {
    }

    private record Shares(ParticipantId owner, CompanyId company, long quantity) {
    }
}
