package bg.tues.miniex.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.Commission;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.PriceBand;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Справедливата цена е 33.00, ботът действа от 10% разлика и взима най-много по 10 акции. Комисионата е 1%. */
class ValueStrategyTest {

    private static final CompanyId COMPANY = new CompanyId(1);
    private static final ParticipantId BOT = new ParticipantId(1);
    private static final ParticipantId OTHER = new ParticipantId(2);
    private static final Money FAIR = Money.of("33.00");

    private final BotStrategy strategy = new ValueStrategy(new BigDecimal("0.10"), 10);
    private final Exchange exchange =
            new Exchange(new Commission(new BigDecimal("0.01")), new PriceBand(new BigDecimal("0.50")));
    private final Account bot = new Account(BOT, Money.of("1000.00"));
    private long nextOrderId = 1;

    @BeforeEach
    void openMarket() {
        Account other = new Account(OTHER, Money.of("100000.00"));
        other.addShares(COMPANY, 1000);
        exchange.open(bot);
        exchange.open(other);
        exchange.list(COMPANY, FAIR);
    }

    @Test
    void buysWhatIsCheap() {
        offer(Side.SELL, 50, "25.00");

        assertThat(decide(FAIR)).containsExactly(buy(10, "25.00"));
    }

    @Test
    void sellsWhatIsExpensive() {
        bot.addShares(COMPANY, 100);
        offer(Side.BUY, 50, "40.00");

        assertThat(decide(FAIR)).containsExactly(sell(10, "40.00"));
    }

    @Test
    void waitsWhenTheDifferenceIsSmall() {
        bot.addShares(COMPANY, 100);
        offer(Side.BUY, 50, "32.00");
        offer(Side.SELL, 50, "32.50");

        assertThat(decide(FAIR)).isEmpty();
    }

    @Test
    void actsFromExactlyTenPercent() {
        bot.addShares(COMPANY, 100);
        offer(Side.BUY, 50, "36.29");
        assertThat(decide(FAIR)).isEmpty();
        offer(Side.BUY, 50, "36.30");
        assertThat(decide(FAIR)).containsExactly(sell(10, "36.30"));
    }

    @Test
    void buysFromExactlyTenPercentBelow() {
        offer(Side.SELL, 50, "29.71");
        assertThat(decide(FAIR)).isEmpty();
        offer(Side.SELL, 50, "29.70");
        assertThat(decide(FAIR)).containsExactly(buy(10, "29.70"));
    }

    @Test
    void takesOnlyTheBestPrice() {
        offer(Side.SELL, 3, "25.00");
        offer(Side.SELL, 50, "26.00");

        assertThat(decide(FAIR)).containsExactly(buy(3, "25.00"));
    }

    @Test
    void neverSpendsMoreThanItHasWithTheCommission() {
        bot.withdraw(Money.of("900.00"));
        offer(Side.SELL, 50, "25.00");

        // 4 x 25.00 = 100.00, но с комисионата са 101.00.
        List<OrderRequest> orders = decide(FAIR);

        assertThat(orders).containsExactly(buy(3, "25.00"));
        place(BOT, orders.getFirst());
        assertThat(bot.cash()).isEqualTo(Money.of("24.25"));
        assertThat(decide(FAIR)).isEmpty();
    }

    @Test
    void sellsOnlySharesItHas() {
        offer(Side.BUY, 50, "40.00");
        assertThat(decide(FAIR)).isEmpty();

        bot.addShares(COMPANY, 4);
        assertThat(decide(FAIR)).containsExactly(sell(4, "40.00"));
    }

    @Test
    void waitsWhenNobodyTrades() {
        bot.addShares(COMPANY, 100);

        assertThat(decide(FAIR)).isEmpty();
    }

    @Test
    void badReportPushesThePriceDown() {
        bot.addShares(COMPANY, 100);
        offer(Side.BUY, 10, "33.00");
        offer(Side.BUY, 10, "31.00");
        offer(Side.BUY, 10, "29.00");
        assertThat(decide(FAIR)).isEmpty();

        // Лош отчет: справедливата цена пада на 27.00 и всичко от 29.70 нагоре вече е скъпо.
        Money afterReport = Money.of("27.00");
        for (List<OrderRequest> orders = decide(afterReport); !orders.isEmpty(); orders = decide(afterReport)) {
            place(BOT, orders.getFirst());
        }

        assertThat(exchange.lastPrice(COMPANY)).isEqualTo(Money.of("31.00"));
        assertThat(exchange.book(COMPANY).bestBid()).contains(Money.of("29.00"));
        assertThat(bot.shares(COMPANY)).isEqualTo(80);
    }

    @Test
    void refusesMeaninglessSettings() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ValueStrategy(BigDecimal.ZERO, 10));
        assertThatIllegalArgumentException().isThrownBy(() -> new ValueStrategy(BigDecimal.ONE, 10));
        assertThatIllegalArgumentException().isThrownBy(() -> new ValueStrategy(new BigDecimal("0.10"), 0));
    }

    private List<OrderRequest> decide(Money fairPrice) {
        return strategy.decide(new MarketView(exchange, BOT, COMPANY, fairPrice));
    }

    private void offer(Side side, long quantity, String price) {
        place(OTHER, OrderRequest.limit(COMPANY, side, quantity, Money.of(price)));
    }

    private void place(ParticipantId participant, OrderRequest request) {
        exchange.place(request.toOrder(new OrderId(nextOrderId++), participant));
    }

    private static OrderRequest buy(long quantity, String price) {
        return OrderRequest.limit(COMPANY, Side.BUY, quantity, Money.of(price));
    }

    private static OrderRequest sell(long quantity, String price) {
        return OrderRequest.limit(COMPANY, Side.SELL, quantity, Money.of(price));
    }
}
