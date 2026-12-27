package bg.tues.miniex;

import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.GameLoop;
import bg.tues.miniex.application.NextQuarterCommand;
import bg.tues.miniex.application.OrderResult;
import bg.tues.miniex.application.PlaceOrderCommand;
import bg.tues.miniex.application.QuarterResult;
import bg.tues.miniex.economy.QuarterReport;
import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.Side;
import bg.tues.miniex.infrastructure.JdbcGameRepository;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Една покупка и едно ново тримесечие в играта от database/seed.sql, показани в конзолата. */
public final class Demo {

    private static final String TICKER = "NOVA";

    private Demo() {
    }

    public static void main(String[] args) throws SQLException {
        try (HikariDataSource dataSource = connect(System.getenv())) {
            GameId game = new GameId(findId(dataSource, "SELECT id FROM games WHERE join_code = ?", "DEMO01"));
            CompanyId company = new CompanyId(
                    findId(dataSource, "SELECT id FROM companies WHERE ticker = ?", TICKER));
            ParticipantId buyer = new ParticipantId(findId(dataSource,
                    "SELECT p.id FROM participants p JOIN users u ON u.id = p.user_id WHERE u.email = ?",
                    "ana@miniex.test"));

            Map<Long, String> tickers = tickers(dataSource);

            JdbcGameRepository repository = new JdbcGameRepository(dataSource);
            print("Before", repository.load(game).exchange(), buyer, company);
            try (GameLoop loop = new GameLoop(game, repository, List.of())) {
                OrderRequest request = OrderRequest.limit(company, Side.BUY, 10, Money.of("49.00"));
                System.out.println("Buy 10 " + TICKER + ", limit 49.00");
                OrderResult result = loop.submit(new PlaceOrderCommand(buyer, request)).join();
                result.trades().forEach(trade ->
                        System.out.printf("  traded %d at %s%n", trade.quantity(), trade.price()));

                QuarterResult quarter = loop.submit(new NextQuarterCommand()).join();
                System.out.println("Quarter " + quarter.quarter().number());
                quarter.quarter().reports().forEach(report -> print(report, tickers));
                quarter.dividends().stream().filter(payment -> payment.participant().equals(buyer))
                        .forEach(payment -> System.out.println("  dividend for the buyer: " + payment.amount()));
            }
            print("After a restart", repository.load(game).exchange(), buyer, company);
        }
    }

    private static HikariDataSource connect(Map<String, String> environment) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(environment.getOrDefault("DB_URL", "jdbc:postgresql://127.0.0.1:5433/miniex"));
        dataSource.setUsername(environment.getOrDefault("DB_USER", "postgres"));
        dataSource.setPassword(environment.getOrDefault("DB_PASSWORD", "postgres"));
        dataSource.setSchema("miniex");
        return dataSource;
    }

    private static long findId(HikariDataSource dataSource, String sql, String key) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, key);
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    throw new IllegalStateException("demo data is missing: " + key);
                }
                return row.getLong(1);
            }
        }
    }

    private static Map<Long, String> tickers(HikariDataSource dataSource) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT id, ticker FROM companies");
             ResultSet row = statement.executeQuery()) {
            Map<Long, String> tickers = new HashMap<>();
            while (row.next()) {
                tickers.put(row.getLong("id"), row.getString("ticker"));
            }
            return tickers;
        }
    }

    private static void print(QuarterReport report, Map<Long, String> tickers) {
        System.out.printf("  %s: expected %s, actual %s, surprise %s%%, dividend %s%n",
                tickers.get(report.company().value()), report.expectedEps(), report.actualEps(),
                report.surprise().movePointRight(2).toPlainString(), report.dividendPerShare());
    }

    private static void print(String title, Exchange exchange, ParticipantId buyer, CompanyId company) {
        Account account = exchange.account(buyer);
        System.out.printf("%s: cash %s, locked %s, %s shares %d, last price %s, best ask %s%n",
                title, account.cash(), account.reservedCash(), TICKER, account.shares(company),
                exchange.lastPrice(company), exchange.book(company).bestAsk().map(Money::toString).orElse("none"));
    }
}
