package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class OrderTest {

    @Test
    void newOrderIsOpen() {
        Order order = marketOrder(10);

        assertThat(order.status()).isEqualTo(OrderStatus.OPEN);
        assertThat(order.remaining()).isEqualTo(10);
    }

    @Test
    void partialFillThenFullFill() {
        Order order = marketOrder(10);

        order.fill(4);
        assertThat(order.status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
        assertThat(order.remaining()).isEqualTo(6);

        order.fill(6);
        assertThat(order.status()).isEqualTo(OrderStatus.FILLED);
        assertThat(order.remaining()).isZero();
    }

    @Test
    void cannotFillMoreThanRemaining() {
        Order order = marketOrder(10);

        assertThatThrownBy(() -> order.fill(11)).isInstanceOf(IllegalArgumentException.class);
        assertThat(order.filled()).isZero();
    }

    @Test
    void finishedOrderCannotChange() {
        Order cancelled = marketOrder(10);
        cancelled.cancel();
        Order filled = marketOrder(10);
        filled.fill(10);

        assertThatThrownBy(() -> cancelled.fill(1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(filled::cancel).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void rejectsNonPositiveQuantity() {
        assertThatThrownBy(() -> marketOrder(0)).isInstanceOf(IllegalArgumentException.class);
    }

    private static Order marketOrder(long quantity) {
        return new MarketOrder(new OrderId(1), new ParticipantId(1), new CompanyId(1), Side.BUY, quantity);
    }
}
