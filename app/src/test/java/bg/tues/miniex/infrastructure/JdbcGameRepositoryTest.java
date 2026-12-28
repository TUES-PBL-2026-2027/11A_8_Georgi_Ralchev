package bg.tues.miniex.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import bg.tues.miniex.application.BotRoundCommand;
import bg.tues.miniex.application.CancelOrderCommand;
import bg.tues.miniex.application.GameId;
import bg.tues.miniex.application.GameLoop;
import bg.tues.miniex.application.NextQuarterCommand;
import bg.tues.miniex.application.OrderResult;
import bg.tues.miniex.application.PlaceOrderCommand;
import bg.tues.miniex.application.QuarterResult;
import bg.tues.miniex.economy.Company;
import bg.tues.miniex.economy.Economy;
import bg.tues.miniex.economy.FairPrice;
import bg.tues.miniex.economy.Quarter;
import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderRejectedException;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.Side;
import com.zaxxer.hikari.HikariDataSource;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container.ExecResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

/**
 * Истински PostgreSQL с играта от database/seed.sql: маркет мейкърът продава 40 NOVA по 48.50,
 * а Борис чака да купи 20 VOLT по 30.00.
 */
@Testcontainers(disabledWithoutDocker = true)
class JdbcGameRepositoryTest {

    private static final Path SCRIPTS = Path.of("..", "database");

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16")
            .withCopyFileToContainer(MountableFile.forHostPath(SCRIPTS.resolve("schema.sql")), "/sql/schema.sql")
            .withCopyFileToContainer(MountableFile.forHostPath(SCRIPTS.resolve("seed.sql")), "/sql/seed.sql");

    private HikariDataSource dataSource;
    private GameId game;
    private CompanyId nova;
    private ParticipantId ana;
    private ParticipantId boris;
    private ParticipantId marketMaker;
    private GameLoop loop;

    @BeforeEach
    void freshDemoGame() throws Exception {
        runScript("schema.sql");
        runScript("seed.sql");
        dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(POSTGRES.getJdbcUrl());
        dataSource.setUsername(POSTGRES.getUsername());
        dataSource.setPassword(POSTGRES.getPassword());
        dataSource.setSchema("miniex");
        dataSource.setMaximumPoolSize(3);

        game = new GameId(number("SELECT id FROM games").longValue());
        nova = new CompanyId(number("SELECT id FROM companies WHERE ticker = 'NOVA'").longValue());
        ana = player("Ана");
        boris = player("Борис");
        marketMaker = new ParticipantId(
                number("SELECT id FROM participants WHERE bot_type = 'MARKET_MAKER'").longValue());
        loop = startServer();
    }

    @AfterEach
    void close() {
        loop.close();
        dataSource.close();
    }

    @Test
    void tradeSurvivesARestart() {
        Money cashBefore = afterRestart().account(ana).cash();

        OrderResult result = place(ana, OrderRequest.limit(nova, Side.BUY, 25, Money.of("49.00")));

        assertThat(result.trades()).extracting("price", "quantity")
                .containsExactly(tuple(Money.of("48.50"), 25L));
        Exchange restarted = afterRestart();
        // 25 x 48.50 = 1212.50 и 0.1% комисиона = 1.21
        assertThat(restarted.account(ana).cash()).isEqualTo(cashBefore.minus(Money.of("1213.71")));
        assertThat(restarted.account(ana).shares(nova)).isEqualTo(35);
        assertThat(restarted.book(nova).quantityAt(Side.SELL, Money.of("48.50"))).isEqualTo(15);
        assertThat(restarted.lastPrice(nova)).isEqualTo(Money.of("48.50"));
    }

    @Test
    void powerCutInTheMiddleLeavesNothingOfTheTrade() throws SQLException {
        String before = snapshot();
        execute("""
                CREATE FUNCTION power_cut() RETURNS trigger LANGUAGE plpgsql AS
                $$ BEGIN RAISE EXCEPTION 'power cut'; END $$""");
        // Акциите се записват последни: дотогава поръчките, сделката и парите вече са изпратени към базата.
        execute("CREATE TRIGGER cut BEFORE INSERT OR UPDATE ON holdings FOR EACH ROW EXECUTE FUNCTION power_cut()");

        assertThatThrownBy(() -> place(ana, OrderRequest.market(nova, Side.BUY, 25)))
                .hasRootCauseMessage("ERROR: power cut\n  Where: PL/pgSQL function power_cut() line 1 at RAISE");
        assertThat(snapshot()).isEqualTo(before);

        execute("DROP TRIGGER cut ON holdings");
        assertThat(place(ana, OrderRequest.market(nova, Side.BUY, 25)).trades()).hasSize(1);
    }

    @Test
    void partlyFilledOrderKeepsWaitingAfterARestart() {
        OrderResult placed = place(ana, OrderRequest.limit(nova, Side.BUY, 50, Money.of("48.50")));
        restartServer();

        Account account = afterRestart().account(ana);
        // Остават 10 x 48.50 = 485.00 и 0.48 комисиона.
        assertThat(account.reservedCash()).isEqualTo(Money.of("485.48"));
        loop.submit(new CancelOrderCommand(ana, placed.order().id())).join();

        assertThat(afterRestart().account(ana).reservedCash()).isEqualTo(Money.ZERO);
        assertThat(afterRestart().book(nova).bestBid()).isEmpty();
    }

    @Test
    void databaseAgreesWithMemoryAfterManyRandomOrders() throws SQLException {
        Random random = new Random(7);
        List<ParticipantId> traders = List.of(ana, boris, marketMaker);
        for (int i = 0; i < 300; i++) {
            Side side = random.nextBoolean() ? Side.BUY : Side.SELL;
            Money price = new Money(new BigDecimal("48.00").add(BigDecimal.valueOf(random.nextInt(101), 2)));
            long quantity = 1 + random.nextInt(8);
            ParticipantId trader = traders.get(random.nextInt(3));
            cancelWaitingOrders(trader);
            placeOrBeRejected(trader, random.nextInt(3) == 0
                    ? OrderRequest.market(nova, side, quantity)
                    : OrderRequest.limit(nova, side, quantity, price));
        }

        assertThat(number("SELECT count(*) FROM trades").intValue()).isGreaterThan(30);
        assertCashMatchesLedger();
        Exchange restarted = afterRestart();
        for (ParticipantId trader : traders) {
            assertThat(restarted.account(trader).reservedCash().amount()).isEqualByComparingTo(
                    number("SELECT reserved_cash FROM participants WHERE id = " + trader.value()));
            assertThat(restarted.account(trader).availableShares(nova)).isEqualTo(number("""
                    SELECT quantity - reserved_quantity FROM holdings
                    WHERE company_id = %d AND participant_id = %d""".formatted(nova.value(), trader.value())).longValue());
        }
    }

    @Test
    void quarterIsStoredWithItsReportsAndDividends() throws SQLException {
        Money cashBefore = afterRestart().account(ana).cash();

        QuarterResult result = loop.submit(new NextQuarterCommand()).join();

        assertThat(number("SELECT current_quarter FROM games")).isEqualByComparingTo("2");
        assertThat(number("SELECT count(*) FROM quarter_reports WHERE quarter_no = 2")).isEqualByComparingTo("3");
        // Ана има 10 акции NOVA и нищо друго.
        Money dividend = new Money(number("""
                SELECT round(10 * dividend_per_share, 2) FROM quarter_reports
                WHERE quarter_no = 2 AND company_id = """ + nova.value()));
        assertThat(dividend.isPositive()).isTrue();
        assertThat(result.dividends()).filteredOn(payment -> payment.participant().equals(ana))
                .extracting("amount").containsExactly(dividend);
        assertThat(afterRestart().account(ana).cash()).isEqualTo(cashBefore.plus(dividend));
        assertCashMatchesLedger();
    }

    @Test
    void gameStartsAtTheFairPrice() throws SQLException {
        // Първото тримесечие още не е минало: неразпределената му печалба не е била в компанията.
        assertThat(number("""
                SELECT count(*) FROM companies c
                JOIN sectors s ON s.id = c.sector_id
                JOIN quarter_reports q ON q.company_id = c.id AND q.quarter_no = 1
                WHERE c.initial_price <> round(
                    s.fair_pe * (SELECT sum(actual_eps) FROM quarter_reports r
                                 WHERE r.company_id = c.id AND r.quarter_no BETWEEN -3 AND 0)
                    + c.cash_per_share - (q.actual_eps - q.dividend_per_share), 2)
                """)).isEqualByComparingTo("0");
    }

    @Test
    void fairPriceUsesTheLastFourReportsAlsoAfterARestart() {
        // 22 × (0.50 + 0.51 + 0.52 + 0.61) + 4.00
        assertThat(economyFromDatabase().fairPrice(nova)).isEqualTo(Money.of("51.08"));

        Quarter next = loop.submit(new NextQuarterCommand()).join().quarter();

        Company company = next.companies().stream().filter(c -> c.id().equals(nova)).findFirst().orElseThrow();
        assertThat(company.lastYearEps()).startsWith(new BigDecimal("0.5100"), new BigDecimal("0.5200"),
                new BigDecimal("0.6100"));
        assertThat(economyFromDatabase().fairPrice(nova))
                .isEqualTo(FairPrice.of(new BigDecimal("22"), company.lastYearEps(), company.cashPerShare()));
    }

    @Test
    void restartDoesNotChangeTheNextQuarters() {
        for (int i = 0; i < 5; i++) {
            Quarter fromDatabase = economyFromDatabase().nextQuarter();

            Quarter fromMemory = loop.submit(new NextQuarterCommand()).join().quarter();

            assertThat(fromMemory).usingRecursiveComparison()
                    .withComparatorForType(BigDecimal::compareTo, BigDecimal.class).isEqualTo(fromDatabase);
        }
    }

    @Test
    void powerCutDuringTheReportsLeavesTheOldQuarter() throws SQLException {
        String before = snapshot();
        execute("""
                CREATE FUNCTION power_cut() RETURNS trigger LANGUAGE plpgsql AS
                $$ BEGIN RAISE EXCEPTION 'power cut'; END $$""");
        // Парите на участниците се записват последни: отчетите и дивидентите вече са изпратени към базата.
        execute("CREATE TRIGGER cut BEFORE UPDATE ON participants FOR EACH ROW EXECUTE FUNCTION power_cut()");

        assertThatThrownBy(() -> loop.submit(new NextQuarterCommand()).join())
                .hasStackTraceContaining("power cut");
        assertThat(snapshot()).isEqualTo(before);

        execute("DROP TRIGGER cut ON participants");
        assertThat(loop.submit(new NextQuarterCommand()).join().quarter().number()).isEqualTo(2);
    }

    @Test
    void botsTradeAloneAndTheDatabaseFollows() throws SQLException {
        long tradesBefore = number("SELECT count(*) FROM trades").longValue();

        for (int i = 0; i < 40; i++) {
            loop.submit(new BotRoundCommand()).join();
        }

        assertThat(number("SELECT count(*) FROM trades").longValue()).isGreaterThan(tradesBefore + 20);
        // Нито една акция не се е появила или изчезнала.
        assertThat(number("""
                SELECT count(*) FROM companies c
                WHERE c.shares_outstanding <> (SELECT sum(quantity) FROM holdings h WHERE h.company_id = c.id)
                """)).isEqualByComparingTo("0");
        assertThat(number("SELECT count(*) FROM orders WHERE status = 'CANCELLED' AND filled_quantity = 0"))
                .isEqualByComparingTo("0");
        assertCashMatchesLedger();
        Exchange restarted = afterRestart();
        assertThat(restarted.account(marketMaker).reservedCash().amount()).isEqualByComparingTo(
                number("SELECT reserved_cash FROM participants WHERE id = " + marketMaker.value()));
        assertThat(restarted.waitingOrders(marketMaker)).hasSizeBetween(3, 6);
    }

    @Test
    void unknownGameIsAnError() {
        assertThatThrownBy(() -> new JdbcGameRepository(dataSource).load(new GameId(999)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private OrderResult place(ParticipantId participant, OrderRequest request) {
        return loop.submit(new PlaceOrderCommand(participant, request)).join();
    }

    private void placeOrBeRejected(ParticipantId participant, OrderRequest request) {
        try {
            place(participant, request);
        } catch (CompletionException e) {
            assertThat(e).hasCauseInstanceOf(OrderRejectedException.class);
        }
    }

    /** Който пуска нова поръчка, първо маха старите си, за да не се срещне сам със себе си. */
    private void cancelWaitingOrders(ParticipantId participant) throws SQLException {
        String ids = text("""
                SELECT coalesce(string_agg(id::text, ','), '') FROM orders
                WHERE status IN ('OPEN', 'PARTIALLY_FILLED') AND participant_id = %d AND company_id = %d
                """.formatted(participant.value(), nova.value()));
        for (String id : ids.isEmpty() ? new String[0] : ids.split(",")) {
            loop.submit(new CancelOrderCommand(participant, new OrderId(Long.parseLong(id)))).join();
        }
    }

    private GameLoop startServer() {
        return new GameLoop(game, new JdbcGameRepository(dataSource), List.of());
    }

    private void restartServer() {
        loop.close();
        loop = startServer();
    }

    /** Какво би видял нов сървър, който тепърва зарежда играта. */
    private Exchange afterRestart() {
        return new JdbcGameRepository(dataSource).load(game).exchange();
    }

    private Economy economyFromDatabase() {
        return new JdbcGameRepository(dataSource).load(game).economy();
    }

    private void assertCashMatchesLedger() throws SQLException {
        assertThat(number("""
                SELECT count(*) FROM participants p
                WHERE p.cash <> (SELECT sum(amount) FROM ledger_entries l WHERE l.participant_id = p.id)
                """)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    private String snapshot() throws SQLException {
        return text("""
                SELECT concat_ws(E'\\n',
                    (SELECT string_agg(g::text, ';' ORDER BY id) FROM games g),
                    (SELECT string_agg(s::text, ';' ORDER BY id) FROM sectors s),
                    (SELECT string_agg(c::text, ';' ORDER BY id) FROM companies c),
                    (SELECT string_agg(q::text, ';' ORDER BY id) FROM quarter_reports q),
                    (SELECT string_agg(o::text, ';' ORDER BY id) FROM orders o),
                    (SELECT string_agg(t::text, ';' ORDER BY id) FROM trades t),
                    (SELECT string_agg(l::text, ';' ORDER BY id) FROM ledger_entries l),
                    (SELECT string_agg(p::text, ';' ORDER BY id) FROM participants p),
                    (SELECT string_agg(h::text, ';' ORDER BY participant_id, company_id) FROM holdings h))
                """);
    }

    private ParticipantId player(String name) throws SQLException {
        return new ParticipantId(number("""
                SELECT p.id FROM participants p JOIN users u ON u.id = p.user_id
                WHERE u.display_name = '%s'""".formatted(name)).longValue());
    }

    private BigDecimal number(String sql) throws SQLException {
        return new BigDecimal(text(sql));
    }

    private String text(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getString(1);
        }
    }

    private void execute(String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static void runScript(String name) throws Exception {
        ExecResult result = POSTGRES.execInContainer("psql", "-q", "-v", "ON_ERROR_STOP=1",
                "-U", POSTGRES.getUsername(), "-d", POSTGRES.getDatabaseName(), "-f", "/sql/" + name);
        assertThat(result.getExitCode()).as(result.getStderr()).isZero();
    }
}
