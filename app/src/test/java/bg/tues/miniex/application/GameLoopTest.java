package bg.tues.miniex.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bg.tues.miniex.economy.Company;
import bg.tues.miniex.economy.Economy;
import bg.tues.miniex.economy.EventTarget;
import bg.tues.miniex.economy.Sector;
import bg.tues.miniex.economy.SectorCycle;
import bg.tues.miniex.economy.SectorId;
import bg.tues.miniex.economy.SimpleGrowthModel;
import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.Commission;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderRejectedException;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.PriceBand;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Продавачът има 1 акция. Всеки от 50-те купувачи има пари за нея. */
class GameLoopTest {

    private static final GameId GAME = new GameId(1);
    private static final CompanyId COMPANY = new CompanyId(1);
    private static final ParticipantId SELLER = new ParticipantId(1000);
    private static final int BUYERS = 50;

    private final FakeRepository repository = new FakeRepository();
    private final List<MarketEvent> events = new ArrayList<>();
    private final GameLoop loop = new GameLoop(GAME, repository, List.of(
            event -> {
                throw new IllegalStateException("broken listener");
            },
            events::add));

    @AfterEach
    void stop() {
        loop.close();
    }

    @Test
    void oneShareIsSoldOnlyOnceWhenEverybodyClicksTogether() {
        loop.submit(sellOneShare()).join();
        CountDownLatch start = new CountDownLatch(1);

        List<CompletableFuture<OrderResult>> clicks = LongStream.rangeClosed(1, BUYERS)
                .mapToObj(ParticipantId::new)
                .map(buyer -> CompletableFuture.supplyAsync(() -> {
                    awaitQuietly(start);
                    return loop.submit(buyOneShare(buyer)).join();
                }, task -> Thread.ofVirtual().start(task)))
                .toList();
        start.countDown();
        List<OrderResult> results = clicks.stream().map(CompletableFuture::join).toList();

        assertThat(results).filteredOn(result -> !result.trades().isEmpty()).hasSize(1);
        assertThat(repository.accounts).extracting(account -> account.shares(COMPANY))
                .containsOnlyOnce(1L);
        assertThat(repository.accounts.stream().mapToLong(account -> account.shares(COMPANY)).sum()).isEqualTo(1);
    }

    @Test
    void publishesTradesEvenWhenAnotherListenerFails() {
        loop.submit(sellOneShare()).join();
        OrderResult result = loop.submit(buyOneShare(new ParticipantId(1))).join();
        loop.close();

        assertThat(events).containsExactly(new TradeExecuted(GAME, result.trades().getFirst()));
    }

    @Test
    void rejectionReachesTheCallerAndNothingIsSaved() {
        PlaceOrderCommand withoutShares = new PlaceOrderCommand(
                new ParticipantId(1), OrderRequest.limit(COMPANY, Side.SELL, 1, Money.of("10.00")));

        assertThatThrownBy(() -> loop.submit(withoutShares).join())
                .isInstanceOf(CompletionException.class)
                .hasCauseInstanceOf(OrderRejectedException.class);
        assertThat(repository.saved).isEmpty();
        loop.submit(sellOneShare()).join();
        assertThat(repository.loads).isEqualTo(1);
    }

    @Test
    void failedSaveReturnsAnErrorAndReloadsTheGame() {
        repository.failNextSave = true;

        assertThatThrownBy(() -> loop.submit(sellOneShare()).join()).hasMessageContaining("database is down");
        OrderResult retried = loop.submit(sellOneShare()).join();

        assertThat(repository.loads).isEqualTo(2);
        assertThat(repository.saved).containsExactly(retried);
        assertThat(events).isEmpty();
    }

    @Test
    void cancelledOrderFreesTheShare() {
        OrderId id = loop.submit(sellOneShare()).join().order().id();

        OrderResult result = loop.submit(new CancelOrderCommand(SELLER, id)).join();

        assertThat(result.accounts().getFirst().availableShares(COMPANY)).isEqualTo(1);
    }

    @Test
    void newQuarterPaysTheOwnerAndPublishesTheReport() {
        loop.submit(sellOneShare()).join();

        QuarterResult result = loop.submit(new NextQuarterCommand()).join();
        loop.close();

        assertThat(result.accounts()).extracting(Account::owner).containsExactly(SELLER);
        // Печалба 2.00 на акция, от която се раздава половината.
        assertThat(result.accounts().getFirst().cash()).isEqualTo(Money.of("101.00"));
        assertThat(events).containsExactly(new QuarterReported(GAME, result.quarter().reports().getFirst()));
    }

    @Test
    void eventIsAnnouncedNowAndFeltInTheNextReport() {
        loop.submit(new TriggerEventCommand(new UserId(1), " Скандал ", new EventTarget.WholeMarket(),
                new BigDecimal("-0.50"), 1)).join();

        QuarterResult result = loop.submit(new NextQuarterCommand()).join();
        loop.close();

        assertThat(events.getFirst()).isInstanceOfSatisfying(EventAnnounced.class,
                event -> assertThat(event.title()).isEqualTo("Скандал"));
        assertThat(result.quarter().reports().getFirst().surprise()).isEqualByComparingTo("-0.50");
    }

    @Test
    void eventForAnUnknownCompanyIsRefused() {
        TriggerEventCommand command = new TriggerEventCommand(new UserId(1), "Скандал",
                new EventTarget.OneCompany(new CompanyId(99)), new BigDecimal("-0.50"), 1);

        assertThatThrownBy(() -> loop.submit(command).join()).hasCauseInstanceOf(RefusedException.class);
        assertThat(repository.saved).isEmpty();
    }

    private static PlaceOrderCommand sellOneShare() {
        return new PlaceOrderCommand(SELLER, OrderRequest.limit(COMPANY, Side.SELL, 1, Money.of("10.00")));
    }

    private static PlaceOrderCommand buyOneShare(ParticipantId buyer) {
        return new PlaceOrderCommand(buyer, OrderRequest.limit(COMPANY, Side.BUY, 1, Money.of("10.00")));
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Помни какво е записано и зарежда винаги началото на играта. */
    private static final class FakeRepository implements GameRepository {

        private final AtomicLong lastId = new AtomicLong(10_000);
        private final IdGenerator ids = new IdGenerator() {
            @Override
            public OrderId nextOrder() {
                return new OrderId(lastId.incrementAndGet());
            }

            @Override
            public ParticipantId nextParticipant() {
                return new ParticipantId(lastId.incrementAndGet());
            }
        };
        private final List<CommandResult> saved = new ArrayList<>();
        private List<Account> accounts = List.of();
        private int loads;
        private boolean failNextSave;

        @Override
        public GameState load(GameId game) {
            loads++;
            Exchange exchange = new Exchange(
                    new Commission(new BigDecimal("0.0010")), new PriceBand(new BigDecimal("0.20")));
            exchange.list(COMPANY, Money.of("10.00"));
            accounts = LongStream.concat(LongStream.rangeClosed(1, BUYERS), LongStream.of(SELLER.value()))
                    .mapToObj(id -> new Account(new ParticipantId(id), Money.of("100.00")))
                    .toList();
            accounts.forEach(exchange::open);
            exchange.account(SELLER).addShares(COMPANY, 1);
            return new GameState(exchange, economy(), List.of(), ids);
        }

        private static Economy economy() {
            SectorId sector = new SectorId(1);
            BigDecimal none = BigDecimal.ZERO;
            return new Economy(new SimpleGrowthModel(), 1, 0,
                    List.of(new Sector(sector, SectorCycle.EXPANSION, none, none, none, BigDecimal.TEN)),
                    List.of(new Company(COMPANY, sector, none, none, new BigDecimal("0.50"),
                            Collections.nCopies(4, new BigDecimal("2.00")), none)),
                    List.of());
        }

        @Override
        public void save(GameId game, CommandResult result) {
            if (failNextSave) {
                failNextSave = false;
                throw new IllegalStateException("database is down");
            }
            saved.add(result);
        }
    }
}
