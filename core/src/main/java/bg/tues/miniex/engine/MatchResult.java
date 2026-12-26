package bg.tues.miniex.engine;

import java.util.List;
import java.util.Optional;

/**
 * Какво е станало с нова поръчка.
 *
 * @param trades        сделките ѝ, по реда на сключване
 * @param matchedOrders чакалите поръчки, с които се е срещнала
 * @param restingOrder  самата поръчка, ако част от нея е останала да чака в книгата
 */
public record MatchResult(List<Trade> trades, List<LimitOrder> matchedOrders, Optional<LimitOrder> restingOrder) {

    public MatchResult {
        trades = List.copyOf(trades);
        matchedOrders = List.copyOf(matchedOrders);
    }
}
