package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class OrderBookTest {

    private final OrderBook book = new OrderBook();

    @Test
    void emptyBookHasNoPrices() {
        assertThat(book.bestBid()).isEmpty();
        assertThat(book.bestAsk()).isEmpty();
    }

    @Test
    void bestBidIsHighestAndBestAskIsLowest() {
        book.rest(order(1, Side.BUY, 10, "9.80"));
        book.rest(order(2, Side.BUY, 10, "9.90"));
        book.rest(order(3, Side.SELL, 10, "10.20"));
        book.rest(order(4, Side.SELL, 10, "10.10"));

        assertThat(book.bestBid()).contains(Money.of("9.90"));
        assertThat(book.bestAsk()).contains(Money.of("10.10"));
    }

    @Test
    void earlierOrderIsFirstAtSamePrice() {
        LimitOrder earlier = order(1, Side.SELL, 30, "10.00");
        book.rest(earlier);
        book.rest(order(2, Side.SELL, 40, "10.00"));

        assertThat(book.first(Side.SELL)).contains(earlier);
        assertThat(book.quantityAt(Side.SELL, Money.of("10.00"))).isEqualTo(70);
    }

    @Test
    void removingLastOrderAtAPriceUncoversTheNextPrice() {
        book.rest(order(1, Side.SELL, 10, "10.00"));
        book.rest(order(2, Side.SELL, 10, "10.20"));

        assertThat(book.remove(new OrderId(1))).isPresent();

        assertThat(book.bestAsk()).contains(Money.of("10.20"));
        assertThat(book.remove(new OrderId(1))).isEmpty();
    }

    @Test
    void rejectsDuplicateAndFinishedOrders() {
        LimitOrder waiting = order(1, Side.BUY, 10, "9.00");
        book.rest(waiting);
        LimitOrder cancelled = order(2, Side.BUY, 10, "9.00");
        cancelled.cancel();

        assertThatThrownBy(() -> book.rest(waiting)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> book.rest(cancelled)).isInstanceOf(IllegalArgumentException.class);
    }

    private static LimitOrder order(long id, Side side, long quantity, String price) {
        return new LimitOrder(new OrderId(id), new ParticipantId(id), new CompanyId(1), side, quantity, Money.of(price));
    }
}
