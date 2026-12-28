package bg.tues.miniex.bot;

import static org.assertj.core.api.Assertions.assertThat;

import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.Commission;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.Order;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderRejectedException;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.PriceBand;
import bg.tues.miniex.engine.RejectReason;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Ботовете сами на борсата с общо 10 000 акции. Преди отчета цената и справедливата цена са 33.00. */
class BotsTogetherTest {

    private static final CompanyId COMPANY = new CompanyId(1);
    private static final Money START = Money.of("33.00");
    private static final int HISTORY = 10;

    private final Exchange exchange =
            new Exchange(new Commission(new BigDecimal("0.001")), new PriceBand(new BigDecimal("0.20")));
    private final List<BotStrategy> bots = new ArrayList<>();
    private final List<Order> waiting = new ArrayList<>();
    private final List<Money> prices = new ArrayList<>();
    private long nextOrderId = 1;

    @Test
    void priceStaysWhileItIsFairAndNobodyGuesses() {
        openMaker();
        openValue();

        play(50, START);

        assertThat(prices).containsOnly(START);
    }

    /** Долната и горната граница са на 10% от справедливата цена: там чакат офертите на бота за стойност. */
    @ParameterizedTest
    @CsvSource({"33.00, 29.70, 36.30", "27.00, 24.30, 29.70", "40.00, 36.00, 44.00"})
    void priceFollowsTheReportAndStaysNearTheFairPrice(String fairPrice, String lowest, String highest) {
        for (int seed = 1; seed <= 5; seed++) {
            BotsTogetherTest market = new BotsTogetherTest();
            market.openMaker();
            market.openValue();
            market.openTrend();
            market.openNoise(seed);

            market.play(1000, Money.of(fairPrice));

            // Първите 100 хода са времето, за което пазарът приема новината.
            List<Money> settled = market.prices.subList(100, 1000);
            assertThat(settled).allSatisfy(price ->
                    assertThat(price).isBetween(Money.of(lowest), Money.of(highest)));
            assertThat(settled.stream().distinct().count()).as("the price keeps moving").isGreaterThan(50);
            assertThat(market.allShares()).isEqualTo(10_000);
        }
    }

    @Test
    void withoutTheValueBotTheTrendBlowsABubble() {
        openMaker();
        openTrend();
        openNoise(1);

        play(1000, START);

        assertThat(prices).anySatisfy(price -> assertThat(price).isGreaterThan(Money.of("49.50")));
    }

    private void openMaker() {
        open(new MarketMakerStrategy(new BigDecimal("0.01"), 20, 4000, 1000, new BigDecimal("0.05")),
                "150000.00", 4000);
    }

    /** Порцията му е по-голяма от тази на другите, иначе те биха изяли офертата му и биха минали през нея. */
    private void openValue() {
        open(new ValueStrategy(new BigDecimal("0.10"), 50), "150000.00", 5000);
    }

    private void openTrend() {
        open(new TrendStrategy(new BigDecimal("0.02"), 10), "20000.00", 500);
    }

    private void openNoise(long seed) {
        open(new NoiseStrategy(new SplittableRandom(seed), new BigDecimal("0.01"), 10), "20000.00", 500);
    }

    private void open(BotStrategy bot, String cash, long shares) {
        if (bots.isEmpty()) {
            exchange.list(COMPANY, START);
        }
        bots.add(bot);
        Account account = new Account(idOf(bot), Money.of(cash));
        account.addShares(COMPANY, shares);
        exchange.open(account);
    }

    private void play(int rounds, Money fairPrice) {
        for (int i = 0; i < rounds; i++) {
            prices.add(exchange.lastPrice(COMPANY));
            bots.forEach(bot -> act(bot, fairPrice));
        }
    }

    private void act(BotStrategy bot, Money fairPrice) {
        ParticipantId id = idOf(bot);
        waiting.stream().filter(order -> order.participant().equals(id) && order.status().isActive())
                .forEach(order -> exchange.cancel(id, order.id()));
        waiting.removeIf(order -> !order.status().isActive());

        List<Money> recent = prices.subList(Math.max(0, prices.size() - HISTORY), prices.size());
        bot.decide(new MarketView(exchange, id, COMPANY, fairPrice, recent))
                .forEach(request -> place(request.toOrder(new OrderId(nextOrderId++), id)));
    }

    private void place(Order order) {
        try {
            exchange.place(order);
            waiting.add(order);
        } catch (OrderRejectedException e) {
            // Първата поръчка на бота може да премести цената така, че втората вече да е извън коридора.
            assertThat(e.reason()).isEqualTo(RejectReason.PRICE_OUT_OF_BAND);
        }
    }

    private long allShares() {
        return bots.stream().mapToLong(bot -> exchange.account(idOf(bot)).shares(COMPANY)).sum();
    }

    private ParticipantId idOf(BotStrategy bot) {
        return new ParticipantId(bots.indexOf(bot) + 1);
    }
}
