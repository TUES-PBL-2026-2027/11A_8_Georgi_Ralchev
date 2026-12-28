package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.BotRoundResult;
import bg.tues.miniex.application.CommandResult;
import bg.tues.miniex.application.EventResult;
import bg.tues.miniex.application.FinishResult;
import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.JoinResult;
import bg.tues.miniex.application.OrderResult;
import bg.tues.miniex.application.QuarterResult;
import bg.tues.miniex.economy.EconomicEvent;
import bg.tues.miniex.economy.EventTarget;
import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.CashMovement;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.LimitOrder;
import bg.tues.miniex.engine.Order;
import bg.tues.miniex.engine.Trade;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Превръща резултата от една команда в редове в базата. Транзакцията е грижа на викащия. */
final class ResultWriter {

    // Нова поръчка се добавя, а на вече записана се обновява само това, което може да се промени.
    private static final String SAVE_ORDER = """
            INSERT INTO orders (id, participant_id, company_id, game_id, side, type, limit_price,
                                quantity, filled_quantity, status)
            OVERRIDING SYSTEM VALUE
            VALUES (?, ?, ?, ?, ?::order_side, ?::order_type, ?, ?, ?, ?::order_status)
            ON CONFLICT (id) DO UPDATE
            SET filled_quantity = EXCLUDED.filled_quantity, status = EXCLUDED.status
            """;

    private static final String INSERT_TRADE = """
            INSERT INTO trades (company_id, buy_order_id, sell_order_id, price, quantity)
            VALUES (?, ?, ?, ?, ?)
            RETURNING id
            """;

    private static final String INSERT_MOVEMENT = """
            INSERT INTO ledger_entries (participant_id, amount, reason, trade_id)
            VALUES (?, ?, ?::ledger_reason, ?)
            """;

    private static final String UPDATE_CASH = """
            UPDATE participants SET cash = ?, reserved_cash = ? WHERE id = ? AND game_id = ?
            """;

    private static final String SAVE_HOLDING = """
            INSERT INTO holdings (participant_id, company_id, game_id, quantity, reserved_quantity)
            VALUES (?, ?, ?, ?, ?)
            ON CONFLICT (participant_id, company_id) DO UPDATE
            SET quantity = EXCLUDED.quantity, reserved_quantity = EXCLUDED.reserved_quantity
            """;

    private static final String INSERT_EVENT = """
            INSERT INTO economic_events (game_id, target, sector_id, company_id, title, effect, start_quarter,
                                         duration_quarters, triggered_by)
            VALUES (?, ?::event_target, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final String INSERT_PLAYER = """
            INSERT INTO participants (id, game_id, user_id, cash) OVERRIDING SYSTEM VALUE VALUES (?, ?, ?, ?)
            """;

    private static final String INSERT_DEPOSIT = """
            INSERT INTO ledger_entries (participant_id, amount, reason) VALUES (?, ?, 'INITIAL_DEPOSIT')
            """;

    private final Connection connection;
    private final GameId game;

    ResultWriter(Connection connection, GameId game) {
        this.connection = connection;
        this.game = game;
    }

    void write(CommandResult result) throws SQLException {
        switch (result) {
            case OrderResult order -> writeOrder(order);
            case QuarterResult quarter -> writeQuarter(quarter);
            case BotRoundResult round -> writeBotRound(round);
            case EventResult event -> writeEvent(event);
            case JoinResult join -> writeJoin(join);
            case FinishResult finish -> writeFinish(finish);
        }
    }

    private void writeEvent(EventResult result) throws SQLException {
        EconomicEvent event = result.event();
        Long sector = event.target() instanceof EventTarget.OneSector one ? one.sector().value() : null;
        Long company = event.target() instanceof EventTarget.OneCompany one ? one.id().value() : null;
        String target = switch (event.target()) {
            case EventTarget.WholeMarket all -> "MARKET";
            case EventTarget.OneSector one -> "SECTOR";
            case EventTarget.OneCompany one -> "COMPANY";
        };
        new Sql(connection).update(INSERT_EVENT, game.value(), target, sector, company, result.title(),
                event.effect(), event.startQuarter(), event.durationQuarters(), result.admin().value());
    }

    private void writeJoin(JoinResult result) throws SQLException {
        Sql sql = new Sql(connection);
        BigDecimal cash = result.account().cash().amount();
        sql.update(INSERT_PLAYER, result.account().owner().value(), game.value(), result.user().value(), cash);
        sql.update(INSERT_DEPOSIT, result.account().owner().value(), cash);
    }

    private void writeFinish(FinishResult result) throws SQLException {
        for (OrderResult cancelled : result.cancelled()) {
            writeOrder(cancelled);
        }
        new Sql(connection).update("UPDATE games SET status = 'FINISHED' WHERE id = ?", game.value());
    }

    private void writeBotRound(BotRoundResult round) throws SQLException {
        for (OrderResult withdrawn : round.withdrawn()) {
            // Ботовете сменят офертите си през секунди. Ако пазим и неизпълнените, те ще напълнят таблицата.
            if (withdrawn.order().filled() == 0) {
                deleteOrder(withdrawn.order());
                saveAccounts(withdrawn);
            } else {
                writeOrder(withdrawn);
            }
        }
        for (OrderResult placed : round.placed()) {
            writeOrder(placed);
        }
    }

    private void deleteOrder(Order order) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM orders WHERE id = ?")) {
            statement.setLong(1, order.id().value());
            statement.executeUpdate();
        }
    }

    private void writeQuarter(QuarterResult result) throws SQLException {
        new QuarterWriter(connection, game).write(result);
        for (Account account : result.accounts()) {
            updateCash(account);
        }
    }

    private void writeOrder(OrderResult result) throws SQLException {
        saveOrder(result.order());
        for (Order order : result.matchedOrders()) {
            saveOrder(order);
        }
        Map<Trade, Long> tradeIds = insertTrades(result.trades());
        insertMovements(result.cashMovements(), tradeIds);
        saveAccounts(result);
    }

    private void saveAccounts(OrderResult result) throws SQLException {
        for (Account account : result.accounts()) {
            updateCash(account);
            saveHolding(account, result.order().company());
        }
    }

    private void saveOrder(Order order) throws SQLException {
        BigDecimal limitPrice = order instanceof LimitOrder limit ? limit.limitPrice().amount() : null;
        try (PreparedStatement statement = connection.prepareStatement(SAVE_ORDER)) {
            statement.setLong(1, order.id().value());
            statement.setLong(2, order.participant().value());
            statement.setLong(3, order.company().value());
            statement.setLong(4, game.value());
            statement.setString(5, order.side().name());
            statement.setString(6, limitPrice == null ? "MARKET" : "LIMIT");
            statement.setBigDecimal(7, limitPrice);
            statement.setLong(8, order.quantity());
            statement.setLong(9, order.filled());
            statement.setString(10, order.status().name());
            statement.executeUpdate();
        }
    }

    private Map<Trade, Long> insertTrades(List<Trade> trades) throws SQLException {
        Map<Trade, Long> ids = new HashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(INSERT_TRADE)) {
            for (Trade trade : trades) {
                statement.setLong(1, trade.company().value());
                statement.setLong(2, trade.buyOrder().value());
                statement.setLong(3, trade.sellOrder().value());
                statement.setBigDecimal(4, trade.price().amount());
                statement.setLong(5, trade.quantity());
                try (ResultSet row = statement.executeQuery()) {
                    row.next();
                    ids.put(trade, row.getLong(1));
                }
            }
        }
        return ids;
    }

    private void insertMovements(List<CashMovement> movements, Map<Trade, Long> tradeIds) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(INSERT_MOVEMENT)) {
            for (CashMovement movement : movements) {
                statement.setLong(1, movement.participant().value());
                statement.setBigDecimal(2, movement.amount().amount());
                statement.setString(3, movement.reason().name());
                statement.setLong(4, tradeIds.get(movement.trade()));
                statement.executeUpdate();
            }
        }
    }

    private void updateCash(Account account) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(UPDATE_CASH)) {
            statement.setBigDecimal(1, account.cash().amount());
            statement.setBigDecimal(2, account.reservedCash().amount());
            statement.setLong(3, account.owner().value());
            statement.setLong(4, game.value());
            statement.executeUpdate();
        }
    }

    private void saveHolding(Account account, CompanyId company) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(SAVE_HOLDING)) {
            statement.setLong(1, account.owner().value());
            statement.setLong(2, company.value());
            statement.setLong(3, game.value());
            statement.setLong(4, account.shares(company));
            statement.setLong(5, account.shares(company) - account.availableShares(company));
            statement.executeUpdate();
        }
    }
}
