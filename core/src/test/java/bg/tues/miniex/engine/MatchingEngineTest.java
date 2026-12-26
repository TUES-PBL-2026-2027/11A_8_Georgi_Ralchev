package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Във всеки тест чакат трима продавачи: Ани 50 по 10.20, Борис 30 по 10.00 и Вики 40 по 10.00. */
class MatchingEngineTest {

    private static final CompanyId COMPANY = new CompanyId(1);
    private static final OrderId ANI = new OrderId(1);
    private static final OrderId BORIS = new OrderId(2);
    private static final OrderId VIKI = new OrderId(3);
    private static final OrderId INCOMING = new OrderId(4);

    private final MatchingEngine engine = new MatchingEngine();
    private final OrderBook book = engine.book(COMPANY);

    @BeforeEach
    void threeSellersWait() {
        engine.place(limit(ANI, Side.SELL, 50, "10.20"));
        engine.place(limit(BORIS, Side.SELL, 30, "10.00"));
        engine.place(limit(VIKI, Side.SELL, 40, "10.00"));
    }

    @Test
    void buysFromBestPriceFirstAndFromEarliestAtSamePrice() {
        MatchResult result = engine.place(limit(INCOMING, Side.BUY, 60, "10.10"));

        assertThat(result.trades()).containsExactly(bought(BORIS, "10.00", 30), bought(VIKI, "10.00", 30));
        assertThat(result.restingOrder()).isEmpty();
        assertThat(book.quantityAt(Side.SELL, Money.of("10.00"))).isEqualTo(10);
        assertThat(book.quantityAt(Side.SELL, Money.of("10.20"))).isEqualTo(50);
    }

    @Test
    void unfilledPartOfLimitOrderWaitsInTheBook() {
        LimitOrder order = limit(INCOMING, Side.BUY, 100, "10.10");

        MatchResult result = engine.place(order);

        assertThat(result.trades()).containsExactly(bought(BORIS, "10.00", 30), bought(VIKI, "10.00", 40));
        assertThat(result.restingOrder()).contains(order);
        assertThat(order.status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(book.quantityAt(Side.BUY, Money.of("10.10"))).isEqualTo(30);
        assertThat(book.bestAsk()).contains(Money.of("10.20"));
    }

    @Test
    void marketOrderKeepsBuyingAtWorsePrices() {
        MatchResult result = engine.place(market(Side.BUY, 100));

        assertThat(result.trades()).containsExactly(
                bought(BORIS, "10.00", 30), bought(VIKI, "10.00", 40), bought(ANI, "10.20", 30));
        assertThat(book.quantityAt(Side.SELL, Money.of("10.20"))).isEqualTo(20);
    }

    @Test
    void unfilledPartOfMarketOrderIsCancelled() {
        Order order = market(Side.BUY, 150);

        MatchResult result = engine.place(order);

        assertThat(order.filled()).isEqualTo(120);
        assertThat(order.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(result.restingOrder()).isEmpty();
        assertThat(book.bestAsk()).isEmpty();
        assertThat(book.bestBid()).isEmpty();
    }

    @Test
    void incomingSellTradesAtTheWaitingBuyersPrice() {
        engine.place(limit(new OrderId(10), Side.BUY, 5, "9.80"));

        MatchResult result = engine.place(limit(new OrderId(11), Side.SELL, 5, "9.50"));

        assertThat(result.trades()).containsExactly(
                new Trade(COMPANY, new OrderId(10), new OrderId(11), Money.of("9.80"), 5));
    }

    @Test
    void cancelledOrderNoLongerTrades() {
        assertThat(engine.cancel(BORIS)).map(Order::status).contains(OrderStatus.CANCELLED);

        MatchResult result = engine.place(limit(INCOMING, Side.BUY, 10, "10.00"));

        assertThat(result.trades()).containsExactly(bought(VIKI, "10.00", 10));
        assertThat(engine.cancel(BORIS)).isEmpty();
    }

    @Test
    void companiesHaveSeparateBooks() {
        Order other = new LimitOrder(INCOMING, new ParticipantId(9), new CompanyId(2), Side.BUY, 10, Money.of("99.00"));

        assertThat(engine.place(other).trades()).isEmpty();
    }

    private static Trade bought(OrderId seller, String price, long quantity) {
        return new Trade(COMPANY, INCOMING, seller, Money.of(price), quantity);
    }

    private static LimitOrder limit(OrderId id, Side side, long quantity, String price) {
        return new LimitOrder(id, new ParticipantId(id.value()), COMPANY, side, quantity, Money.of(price));
    }

    private static Order market(Side side, long quantity) {
        return new MarketOrder(INCOMING, new ParticipantId(INCOMING.value()), COMPANY, side, quantity);
    }
}
