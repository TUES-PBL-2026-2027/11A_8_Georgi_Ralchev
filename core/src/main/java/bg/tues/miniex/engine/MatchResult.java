package bg.tues.miniex.engine;

import java.util.List;
import java.util.Optional;

/** Какво е станало с нова поръчка: сделките ѝ и остатъкът, ако е останал да чака в книгата. */
public record MatchResult(List<Trade> trades, Optional<LimitOrder> restingOrder) {

    public MatchResult {
        trades = List.copyOf(trades);
    }
}
