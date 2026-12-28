package bg.tues.miniex.infrastructure;

import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.MarketQueries;
import bg.tues.miniex.application.Portfolio;
import bg.tues.miniex.application.Position;
import bg.tues.miniex.economy.QuarterReport;
import bg.tues.miniex.economy.SectorCycle;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderStatus;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;

public final class JdbcMarketQueries implements MarketQueries {

    private static final String COMPANIES = """
            SELECT c.id, c.ticker, c.name, s.name AS sector, s.cycle, lp.price, c.cash_per_share,
                   (SELECT sum(actual_eps)
                    FROM (SELECT actual_eps FROM quarter_reports
                          WHERE company_id = c.id
                          ORDER BY quarter_no DESC
                          LIMIT 4) last_year) AS yearly_eps
            FROM companies c
            JOIN sectors s ON s.id = c.sector_id
            JOIN v_last_price lp ON lp.company_id = c.id
            WHERE c.game_id = ?
            ORDER BY c.ticker
            """;

    private static final String REPORTS = """
            SELECT r.quarter_no, r.expected_eps, r.actual_eps, r.dividend_per_share
            FROM quarter_reports r
            JOIN companies c ON c.id = r.company_id
            WHERE c.game_id = ? AND c.id = ?
            ORDER BY r.quarter_no DESC
            """;

    private static final String BOOK = """
            SELECT limit_price, sum(quantity - filled_quantity) AS waiting
            FROM orders
            WHERE game_id = ? AND company_id = ? AND side = ?::order_side AND type = 'LIMIT'
              AND status IN ('OPEN', 'PARTIALLY_FILLED')
            GROUP BY limit_price
            ORDER BY limit_price
            """;

    // date_bin слага всяка сделка в кутийка от по няколко минути, а всяка кутийка става една свещ.
    private static final String CANDLES = """
            SELECT * FROM (
                SELECT date_bin(make_interval(mins => ?), t.executed_at, TIMESTAMPTZ '2000-01-01') AS start,
                       (array_agg(t.price ORDER BY t.id))[1] AS open,
                       max(t.price) AS high,
                       min(t.price) AS low,
                       (array_agg(t.price ORDER BY t.id DESC))[1] AS close,
                       sum(t.quantity) AS volume
                FROM trades t
                JOIN companies c ON c.id = t.company_id
                WHERE c.game_id = ? AND c.id = ?
                GROUP BY 1
                ORDER BY 1 DESC
                LIMIT 200
            ) newest
            ORDER BY start
            """;

    private static final String ORDERS = """
            SELECT o.id, c.ticker, o.side, o.limit_price, o.quantity, o.filled_quantity, o.status, o.created_at
            FROM orders o
            JOIN companies c ON c.id = o.company_id
            WHERE o.participant_id = ? AND (NOT ? OR o.status IN ('OPEN', 'PARTIALLY_FILLED'))
            ORDER BY o.id DESC
            LIMIT 100
            """;

    private static final String ACCOUNT = """
            SELECT g.starting_cash, p.cash, p.reserved_cash
            FROM participants p
            JOIN games g ON g.id = p.game_id
            WHERE p.id = ?
            """;

    // Всяка сделка от гледната точка на играча: купил ли е, или е продал.
    private static final String TRADES = """
            SELECT t.company_id, c.ticker, lp.price AS last_price, t.price, t.quantity, o.side
            FROM trades t
            JOIN orders o ON o.id IN (t.buy_order_id, t.sell_order_id)
            JOIN companies c ON c.id = t.company_id
            JOIN v_last_price lp ON lp.company_id = t.company_id
            WHERE o.participant_id = ?
            ORDER BY t.id
            """;

    private static final String LEADERBOARD = """
            SELECT rank() OVER (ORDER BY net_worth DESC) AS place, name, net_worth
            FROM v_leaderboard
            WHERE game_id = ? AND NOT is_bot
            ORDER BY place, name
            """;

    private final Database database;

    public JdbcMarketQueries(DataSource dataSource) {
        this.database = new Database(dataSource);
    }

    @Override
    public List<CompanyQuote> companies(GameId game) {
        return database.run(sql -> sql.list(COMPANIES, JdbcMarketQueries::quote, game.value()));
    }

    @Override
    public List<Report> reports(GameId game, CompanyId company) {
        return database.run(sql -> sql.list(REPORTS, row -> report(company, row), game.value(), company.value()));
    }

    @Override
    public Book book(GameId game, CompanyId company) {
        return database.run(sql -> {
            List<Level> bids = sql.list(BOOK, JdbcMarketQueries::level, game.value(), company.value(), "BUY");
            List<Level> asks = sql.list(BOOK, JdbcMarketQueries::level, game.value(), company.value(), "SELL");
            // И от двете страни най-добрата цена е първа.
            return new Book(bids.reversed(), asks);
        });
    }

    @Override
    public List<Candle> candles(GameId game, CompanyId company, int minutes) {
        return database.run(sql -> sql.list(CANDLES, JdbcMarketQueries::candle, minutes, game.value(),
                company.value()));
    }

    @Override
    public List<OrderLine> orders(ParticipantId participant, boolean onlyOpen) {
        return database.run(sql -> sql.list(ORDERS, JdbcMarketQueries::order, participant.value(), onlyOpen));
    }

    @Override
    public Portfolio portfolio(ParticipantId participant) {
        // Една транзакция с един и същ изглед към данните: парите и сделките са от един и същи миг.
        return database.snapshot(sql -> {
            Map<CompanyId, Position> positions = new LinkedHashMap<>();
            for (OwnTrade trade : sql.list(TRADES, JdbcMarketQueries::trade, participant.value())) {
                positions.merge(trade.before().company(), trade.applyTo(trade.before()),
                        (current, ignored) -> trade.applyTo(current));
            }
            List<Position> held = positions.values().stream().filter(position -> position.quantity() > 0).toList();
            return sql.first(ACCOUNT, row -> new Portfolio(money(row, "starting_cash"), money(row, "cash"),
                    money(row, "reserved_cash"), held), participant.value()).orElseThrow();
        });
    }

    @Override
    public List<Standing> leaderboard(GameId game) {
        return database.run(sql -> sql.list(LEADERBOARD,
                row -> new Standing(row.getInt("place"), row.getString("name"), money(row, "net_worth")),
                game.value()));
    }

    private static CompanyQuote quote(ResultSet row) throws SQLException {
        Money price = money(row, "price");
        BigDecimal yearlyEps = row.getBigDecimal("yearly_eps");
        Optional<BigDecimal> priceToEarnings = yearlyEps.signum() <= 0 ? Optional.empty()
                : Optional.of(price.amount().divide(yearlyEps, 2, RoundingMode.HALF_UP));
        return new CompanyQuote(new CompanyId(row.getLong("id")), row.getString("ticker"), row.getString("name"),
                row.getString("sector"), SectorCycle.valueOf(row.getString("cycle")), price, yearlyEps,
                row.getBigDecimal("cash_per_share"), priceToEarnings);
    }

    private static Report report(CompanyId company, ResultSet row) throws SQLException {
        QuarterReport report = new QuarterReport(company, row.getInt("quarter_no"),
                row.getBigDecimal("expected_eps"), row.getBigDecimal("actual_eps"),
                row.getBigDecimal("dividend_per_share"));
        return new Report(report.quarter(), report.expectedEps(), report.actualEps(), report.surprise(),
                report.dividendPerShare());
    }

    private static Level level(ResultSet row) throws SQLException {
        return new Level(money(row, "limit_price"), row.getLong("waiting"));
    }

    private static Candle candle(ResultSet row) throws SQLException {
        return new Candle(time(row, "start"), money(row, "open"), money(row, "high"), money(row, "low"),
                money(row, "close"), row.getLong("volume"));
    }

    private static OrderLine order(ResultSet row) throws SQLException {
        return new OrderLine(new OrderId(row.getLong("id")), row.getString("ticker"),
                Side.valueOf(row.getString("side")),
                Optional.ofNullable(row.getBigDecimal("limit_price")).map(Money::new), row.getLong("quantity"),
                row.getLong("filled_quantity"), OrderStatus.valueOf(row.getString("status")),
                time(row, "created_at"));
    }

    private static OwnTrade trade(ResultSet row) throws SQLException {
        Position before = Position.empty(new CompanyId(row.getLong("company_id")), row.getString("ticker"),
                money(row, "last_price"));
        return new OwnTrade(before, Side.valueOf(row.getString("side")), row.getLong("quantity"),
                money(row, "price"));
    }

    private static Money money(ResultSet row, String column) throws SQLException {
        return new Money(row.getBigDecimal(column));
    }

    private static Instant time(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    /** @param before празната позиция, от която се тръгва, ако това е първата сделка с компанията */
    private record OwnTrade(Position before, Side side, long quantity, Money price) {

        Position applyTo(Position position) {
            return side == Side.BUY ? position.buy(quantity, price) : position.sell(quantity);
        }
    }
}
