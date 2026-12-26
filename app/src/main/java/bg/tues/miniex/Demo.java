package bg.tues.miniex;

import bg.tues.miniex.application.CommandResult;
import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.GameLoop;
import bg.tues.miniex.application.PlaceOrderCommand;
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
import java.util.List;
import java.util.Map;

/** Една покупка в играта от database/seed.sql, показана в конзолата преди и след „рестарт“. */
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

            JdbcGameRepository repository = new JdbcGameRepository(dataSource);
            print("Before", repository.load(game).exchange(), buyer, company);
            try (GameLoop loop = new GameLoop(game, repository,
                    List.of(event -> System.out.println("  event: " + event)))) {
                OrderRequest request = OrderRequest.limit(company, Side.BUY, 10, Money.of("49.00"));
                System.out.println("Buy 10 " + TICKER + ", limit 49.00");
                CommandResult result = loop.submit(new PlaceOrderCommand(buyer, request)).join();
                System.out.println("  status: " + result.order().status());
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

    private static void print(String title, Exchange exchange, ParticipantId buyer, CompanyId company) {
        Account account = exchange.account(buyer);
        System.out.printf("%s: cash %s, locked %s, %s shares %d, last price %s, best ask %s%n",
                title, account.cash(), account.reservedCash(), TICKER, account.shares(company),
                exchange.lastPrice(company), exchange.book(company).bestAsk().map(Money::toString).orElse("none"));
    }
}
