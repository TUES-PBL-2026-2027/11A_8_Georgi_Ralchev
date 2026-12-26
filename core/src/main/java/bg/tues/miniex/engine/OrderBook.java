package bg.tues.miniex.engine;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;

/** Чакащите limit поръчки за една компания, подредени по цена и време. */
public final class OrderBook {

    // Най-добрата цена е винаги първа: най-високата покупка и най-ниската продажба.
    private final NavigableMap<Money, PriceLevel> bids = new TreeMap<>(Comparator.reverseOrder());
    private final NavigableMap<Money, PriceLevel> asks = new TreeMap<>();
    private final Map<OrderId, LimitOrder> ordersById = new HashMap<>();

    /** Оставя поръчката да чака, зад всички по-ранни на същата цена. */
    public void rest(LimitOrder order) {
        if (!order.status().isActive()) {
            throw new IllegalArgumentException("order " + order.id().value() + " is " + order.status());
        }
        if (ordersById.putIfAbsent(order.id(), order) != null) {
            throw new IllegalArgumentException("order " + order.id().value() + " is already in the book");
        }
        levels(order.side()).computeIfAbsent(order.limitPrice(), price -> new PriceLevel()).add(order);
    }

    /** Маха поръчката от книгата и я връща, или връща празно, ако я няма. */
    public Optional<LimitOrder> remove(OrderId id) {
        LimitOrder order = ordersById.remove(id);
        if (order == null) {
            return Optional.empty();
        }
        NavigableMap<Money, PriceLevel> levels = levels(order.side());
        PriceLevel level = levels.get(order.limitPrice());
        level.remove(order);
        if (level.isEmpty()) {
            levels.remove(order.limitPrice());
        }
        return Optional.of(order);
    }

    /** Поръчката, която е наред от дадената страна: с най-добра цена, а при равна цена най-ранната. */
    public Optional<LimitOrder> first(Side side) {
        return Optional.ofNullable(levels(side).firstEntry()).map(entry -> entry.getValue().first());
    }

    public Optional<Money> bestBid() {
        return first(Side.BUY).map(LimitOrder::limitPrice);
    }

    public Optional<Money> bestAsk() {
        return first(Side.SELL).map(LimitOrder::limitPrice);
    }

    /** Колко акции общо чакат на дадената цена. */
    public long quantityAt(Side side, Money price) {
        PriceLevel level = levels(side).get(price);
        return level == null ? 0 : level.totalQuantity();
    }

    /** Общата стойност на първите {@code quantity} акции от дадената страна, или на всички, ако са по-малко. */
    public Money valueOfBest(Side side, long quantity) {
        Money value = Money.ZERO;
        long needed = quantity;
        for (Map.Entry<Money, PriceLevel> level : levels(side).entrySet()) {
            if (needed == 0) {
                break;
            }
            long taken = Math.min(needed, level.getValue().totalQuantity());
            value = value.plus(level.getKey().times(taken));
            needed -= taken;
        }
        return value;
    }

    /** Чака ли поръчка на същия участник, с която новата би могла да се срещне. */
    public boolean hasOwnOrderAgainst(Order incoming) {
        return ordersById.values().stream()
                .filter(resting -> resting.participant().equals(incoming.participant()))
                .filter(resting -> resting.side() != incoming.side())
                .anyMatch(resting -> incoming.canTradeAt(resting.limitPrice()));
    }

    private NavigableMap<Money, PriceLevel> levels(Side side) {
        return side == Side.BUY ? bids : asks;
    }
}
