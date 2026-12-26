package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class LimitOrderTest {

    @Test
    void buyerAcceptsLimitPriceOrCheaper() {
        LimitOrder buy = limitOrder(Side.BUY, "10.00");

        assertThat(buy.canTradeAt(Money.of("9.99"))).isTrue();
        assertThat(buy.canTradeAt(Money.of("10.00"))).isTrue();
        assertThat(buy.canTradeAt(Money.of("10.01"))).isFalse();
    }

    @Test
    void sellerAcceptsLimitPriceOrHigher() {
        LimitOrder sell = limitOrder(Side.SELL, "10.00");

        assertThat(sell.canTradeAt(Money.of("9.99"))).isFalse();
        assertThat(sell.canTradeAt(Money.of("10.00"))).isTrue();
        assertThat(sell.canTradeAt(Money.of("10.01"))).isTrue();
    }

    @Test
    void rejectsNonPositivePrice() {
        assertThatThrownBy(() -> limitOrder(Side.BUY, "0.00")).isInstanceOf(IllegalArgumentException.class);
    }

    private static LimitOrder limitOrder(Side side, String price) {
        return new LimitOrder(new OrderId(1), new ParticipantId(1), new CompanyId(1), side, 10, Money.of(price));
    }
}
