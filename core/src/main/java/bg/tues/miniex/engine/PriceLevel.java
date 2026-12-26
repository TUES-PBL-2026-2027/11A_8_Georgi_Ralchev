package bg.tues.miniex.engine;

import java.util.ArrayDeque;
import java.util.Deque;

/** Опашка от поръчки на една и съща цена: първата дошла е първа. */
final class PriceLevel {

    private final Deque<LimitOrder> orders = new ArrayDeque<>();

    void add(LimitOrder order) {
        orders.addLast(order);
    }

    void remove(LimitOrder order) {
        orders.remove(order);
    }

    LimitOrder first() {
        return orders.getFirst();
    }

    boolean isEmpty() {
        return orders.isEmpty();
    }

    long totalQuantity() {
        return orders.stream().mapToLong(LimitOrder::remaining).sum();
    }
}
