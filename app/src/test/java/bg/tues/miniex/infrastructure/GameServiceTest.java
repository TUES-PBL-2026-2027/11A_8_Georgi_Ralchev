package bg.tues.miniex.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bg.tues.miniex.application.AuthService;
import bg.tues.miniex.application.BotRoundCommand;
import bg.tues.miniex.application.GameInfo;
import bg.tues.miniex.application.GameLoops;
import bg.tues.miniex.application.GameService;
import bg.tues.miniex.application.GameStatus;
import bg.tues.miniex.application.NewGame;
import bg.tues.miniex.application.Refusal;
import bg.tues.miniex.application.RefusedException;
import bg.tues.miniex.application.User;
import bg.tues.miniex.economy.EventTarget;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Пътят на един потребител: регистрация, вход, нова игра, влизане с код и търговия. */
class GameServiceTest extends DatabaseTest {

    private static final String PASSWORD = "correct horse";

    private AuthService auth;
    private GameLoops loops;
    private GameService games;

    @BeforeEach
    void startServer() {
        auth = authAt(Clock.systemUTC());
        loops = new GameLoops(new JdbcGameRepository(dataSource), List.of());
        games = new GameService(new JdbcGameCatalog(dataSource), loops);
    }

    @AfterEach
    void stopServer() {
        loops.close();
    }

    @Test
    void userLogsInAndOut() {
        User ana = auth.register(" Ana@Test.bg ", PASSWORD, "Ана");

        AuthService.Login login = auth.login("ana@test.bg", PASSWORD);

        assertThat(auth.userOf(login.token())).contains(ana);
        auth.logout(login.token());
        assertThat(auth.userOf(login.token())).isEmpty();
    }

    @Test
    void passwordAndTokenAreNeverStoredAsTheyAre() throws SQLException {
        auth.register("ana@test.bg", PASSWORD, "Ана");
        String token = auth.login("ana@test.bg", PASSWORD).token();

        assertThat(text("SELECT password_hash FROM users")).startsWith("$2a$10$").doesNotContain(PASSWORD);
        assertThat(text("SELECT token_hash FROM sessions")).hasSize(64).isNotEqualTo(token);
    }

    @Test
    void wrongPasswordAndUnknownEmailLookTheSame() {
        auth.register("ana@test.bg", PASSWORD, "Ана");

        assertRefused(Refusal.WRONG_EMAIL_OR_PASSWORD, () -> auth.login("ana@test.bg", "wrong password"));
        assertRefused(Refusal.WRONG_EMAIL_OR_PASSWORD, () -> auth.login("boris@test.bg", PASSWORD));
    }

    @Test
    void oneEmailIsOneAccount() {
        auth.register("ana@test.bg", PASSWORD, "Ана");

        assertRefused(Refusal.EMAIL_TAKEN, () -> auth.register("ANA@test.bg", PASSWORD, "Друга Ана"));
        assertThatIllegalArgumentException().isThrownBy(() -> auth.register("ana", PASSWORD, "Ана"));
        assertThatIllegalArgumentException().isThrownBy(() -> auth.register("a@b", "short", "Ана"));
        assertThatIllegalArgumentException().isThrownBy(() -> auth.register("a@b", "я".repeat(40), "Ана"));
        assertThatIllegalArgumentException().isThrownBy(() -> auth.register("a@b", PASSWORD, "  "));
    }

    @Test
    void sessionExpiresAfterAWeek() {
        auth.register("ana@test.bg", PASSWORD, "Ана");
        String token = auth.login("ana@test.bg", PASSWORD).token();
        Instant now = Instant.now();

        assertThat(authAt(Clock.fixed(now.plus(Duration.ofDays(6)), ZoneOffset.UTC)).userOf(token)).isPresent();
        assertThat(authAt(Clock.fixed(now.plus(Duration.ofDays(8)), ZoneOffset.UTC)).userOf(token)).isEmpty();
    }

    @Test
    void newGameHasAMarketWhereBotsOwnEveryShare() throws SQLException {
        GameInfo game = newGame(user("admin"));

        assertThat(game.joinCode()).matches("[A-Z2-9]{6}");
        assertThat(number("SELECT count(*) FROM companies")).isEqualByComparingTo("6");
        assertThat(number("""
                SELECT count(*) FROM companies c
                WHERE c.shares_outstanding <> (SELECT sum(quantity) FROM holdings h WHERE h.company_id = c.id)
                """)).isEqualByComparingTo("0");
        for (int i = 0; i < 20; i++) {
            loops.of(game.id()).submit(new BotRoundCommand()).join();
        }
        assertThat(number("SELECT count(*) FROM trades").intValue()).isPositive();
    }

    @Test
    void playerJoinsWithTheCodeAndTrades() throws SQLException {
        GameInfo game = newGame(user("admin"));
        User ana = user("ana");

        games.join(ana.id(), " " + game.joinCode().toLowerCase() + " ");
        loops.of(game.id()).submit(new BotRoundCommand()).join();
        var result = games.placeOrder(ana.id(), game.id(), OrderRequest.market(nova(), Side.BUY, 5));

        assertThat(result.order().filled()).isEqualTo(5);
        assertThat(games.gamesOf(ana.id())).extracting(GameInfo::id).containsExactly(game.id());
        // Второто влизане не дава втори път началните пари.
        games.join(ana.id(), game.joinCode());
        assertThat(number("SELECT count(*) FROM participants WHERE user_id = " + ana.id().value()))
                .isEqualByComparingTo("1");
        assertThat(number("SELECT cash FROM participants WHERE user_id = " + ana.id().value()))
                .isLessThan(new BigDecimal("10000"));
    }

    @Test
    void clickingJoinManyTimesGivesOneAccount() throws SQLException {
        GameInfo game = newGame(user("admin"));
        User ana = user("ana");

        List<CompletableFuture<GameInfo>> clicks = IntStream.range(0, 10)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> games.join(ana.id(), game.joinCode()))).toList();

        assertThat(clicks).allSatisfy(click -> assertThat(click.join()).isEqualTo(game));
        assertThat(number("SELECT count(*) FROM participants WHERE user_id IS NOT NULL")).isEqualByComparingTo("1");
        assertThat(number("SELECT count(*) FROM ledger_entries l JOIN participants p ON p.id = l.participant_id "
                + "WHERE p.user_id IS NOT NULL")).isEqualByComparingTo("1");
    }

    @Test
    void onlyTheAdminMovesTheEconomy() throws SQLException {
        User admin = user("admin");
        User ana = user("ana");
        GameInfo game = newGame(admin);
        assertRefused(Refusal.NOT_IN_THIS_GAME, () -> games.nextQuarter(ana.id(), game.id()));
        games.join(ana.id(), game.joinCode());

        assertRefused(Refusal.NOT_THE_ADMIN, () -> games.nextQuarter(ana.id(), game.id()));
        games.triggerEvent(admin.id(), game.id(), "Скандал", new EventTarget.OneCompany(nova()),
                new BigDecimal("-0.40"), 2);
        assertThat(games.nextQuarter(admin.id(), game.id()).quarter().number()).isEqualTo(1);

        assertThat(text("SELECT title || ' ' || target || ' ' || effect || ' ' || start_quarter FROM economic_events"))
                .isEqualTo("Скандал COMPANY -0.4000 1");
        // Събитието продължава две тримесечия и след рестарт.
        assertThat(new JdbcGameRepository(dataSource).load(game.id()).economy().nextQuarter())
                .usingRecursiveComparison()
                .withComparatorForType(BigDecimal::compareTo, BigDecimal.class)
                .isEqualTo(games.nextQuarter(admin.id(), game.id()).quarter());
    }

    @Test
    void finishedGameFreesEverythingAndNeverChangesAgain() throws SQLException {
        User admin = user("admin");
        User ana = user("ana");
        GameInfo game = newGame(admin);
        games.join(ana.id(), game.joinCode());
        loops.of(game.id()).submit(new BotRoundCommand()).join();
        games.placeOrder(ana.id(), game.id(), OrderRequest.limit(nova(), Side.BUY, 10, Money.of("40.50")));
        assertRefused(Refusal.NOT_THE_ADMIN, () -> games.finish(ana.id(), game.id()));

        games.finish(admin.id(), game.id());

        assertThat(number("SELECT count(*) FROM orders WHERE status IN ('OPEN', 'PARTIALLY_FILLED')"))
                .isEqualByComparingTo("0");
        assertThat(number("SELECT sum(reserved_cash) FROM participants")).isEqualByComparingTo("0");
        assertThat(number("SELECT sum(reserved_quantity) FROM holdings")).isEqualByComparingTo("0");
        assertThat(games.gamesOf(ana.id())).extracting(GameInfo::status).containsExactly(GameStatus.FINISHED);
        assertNothingWorksIn(game, admin, ana);
        // Същото е и за сървър, който тепърва зарежда играта.
        try (GameLoops restarted = new GameLoops(new JdbcGameRepository(dataSource), List.of())) {
            games = new GameService(new JdbcGameCatalog(dataSource), restarted);
            assertNothingWorksIn(game, admin, ana);
            assertThat(new JdbcGameCatalog(dataSource).running()).isEmpty();
        }
    }

    private void assertNothingWorksIn(GameInfo game, User admin, User player) {
        assertRefused(Refusal.GAME_FINISHED,
                () -> games.placeOrder(player.id(), game.id(), OrderRequest.market(nova(), Side.BUY, 1)));
        assertRefused(Refusal.GAME_FINISHED, () -> games.nextQuarter(admin.id(), game.id()));
        assertRefused(Refusal.GAME_FINISHED, () -> games.finish(admin.id(), game.id()));
        assertRefused(Refusal.UNKNOWN_GAME, () -> games.join(user("late" + System.nanoTime()).id(), game.joinCode()));
    }

    @Test
    void outsidersAndWrongCodesAreRefused() {
        GameInfo game = newGame(user("admin"));
        User ana = user("ana");

        assertRefused(Refusal.UNKNOWN_GAME, () -> games.join(ana.id(), "WRONG1"));
        assertRefused(Refusal.NOT_IN_THIS_GAME, () -> games.requireAccess(ana.id(), game.id()));
        assertRefused(Refusal.NOT_IN_THIS_GAME,
                () -> games.placeOrder(ana.id(), game.id(), OrderRequest.market(new CompanyId(1), Side.BUY, 1)));
    }

    private AuthService authAt(Clock clock) {
        return new AuthService(new JdbcUserRepository(dataSource), new JdbcSessionRepository(dataSource),
                new BCryptHasher(), clock);
    }

    private User user(String name) {
        return auth.register(name + "@test.bg", PASSWORD, name);
    }

    private GameInfo newGame(User admin) {
        return games.create(new NewGame("Клас 11А", admin.id(), Money.of("10000.00"), 42));
    }

    private CompanyId nova() {
        try {
            return new CompanyId(number("SELECT id FROM companies WHERE ticker = 'NOVA'").longValue());
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertRefused(Refusal reason, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(RefusedException.class,
                refused -> assertThat(refused.reason()).isEqualTo(reason));
    }
}
