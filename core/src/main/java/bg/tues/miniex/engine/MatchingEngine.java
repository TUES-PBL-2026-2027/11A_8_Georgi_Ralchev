package bg.tues.miniex.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Сдвоява всяка нова поръчка с чакащите от другата страна на книгата. */
public final class MatchingEngine {

    private final Map<CompanyId, OrderBook> books = new HashMap<>();

    public MatchResult place(Order incoming) {
        OrderBook book = book(incoming.company());
        List<Trade> trades = match(incoming, book);
        return new MatchResult(trades, restOrCancel(incoming, book));
    }

    /** Отменя чакаща поръчка. Връща празно, ако тя вече не е в никоя книга. */
    public Optional<LimitOrder> cancel(OrderId id) {
        Optional<LimitOrder> removed = books.values().stream()
                .map(book -> book.remove(id))
                .flatMap(Optional::stream)
                .findFirst();
        removed.ifPresent(Order::cancel);
        return removed;
    }

    public OrderBook book(CompanyId company) {
        return books.computeIfAbsent(company, id -> new OrderBook());
    }

    private static List<Trade> match(Order incoming, OrderBook book) {
        List<Trade> trades = new ArrayList<>();
        while (incoming.remaining() > 0) {
            Optional<LimitOrder> next = book.first(incoming.side().opposite());
            if (next.isEmpty() || !incoming.canTradeAt(next.get().limitPrice())) {
                break;
            }
            trades.add(trade(incoming, next.get(), book));
        }
        return trades;
    }

    /** Сделката става на цената на чакащата поръчка, защото тя е била обявена първа. */
    private static Trade trade(Order incoming, LimitOrder resting, OrderBook book) {
        long quantity = Math.min(incoming.remaining(), resting.remaining());
        incoming.fill(quantity);
        resting.fill(quantity);
        if (resting.remaining() == 0) {
            book.remove(resting.id());
        }
        boolean incomingBuys = incoming.side() == Side.BUY;
        OrderId buyOrder = incomingBuys ? incoming.id() : resting.id();
        OrderId sellOrder = incomingBuys ? resting.id() : incoming.id();
        return new Trade(incoming.company(), buyOrder, sellOrder, resting.limitPrice(), quantity);
    }

    /** Остатъкът от limit поръчка чака в книгата, а от market поръчка се отменя. */
    private static Optional<LimitOrder> restOrCancel(Order incoming, OrderBook book) {
        if (incoming.remaining() == 0) {
            return Optional.empty();
        }
        if (incoming instanceof LimitOrder limitOrder) {
            book.rest(limitOrder);
            return Optional.of(limitOrder);
        }
        incoming.cancel();
        return Optional.empty();
    }
}
