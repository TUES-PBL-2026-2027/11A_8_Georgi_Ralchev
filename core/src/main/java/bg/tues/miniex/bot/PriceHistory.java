package bg.tues.miniex.bot;

import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Цените от последните няколко хода на ботовете. След рестарт започва празна и се пълни отново. */
public final class PriceHistory {

    private final int size;
    private final Map<CompanyId, Deque<Money>> prices = new HashMap<>();

    public PriceHistory(int size) {
        if (size <= 0) {
            throw new IllegalArgumentException("history size must be positive: " + size);
        }
        this.size = size;
    }

    public void add(CompanyId company, Money price) {
        Deque<Money> recent = prices.computeIfAbsent(company, id -> new ArrayDeque<>());
        recent.addLast(price);
        if (recent.size() > size) {
            recent.removeFirst();
        }
    }

    /** Първо най-старата. */
    public List<Money> of(CompanyId company) {
        return List.copyOf(prices.getOrDefault(company, new ArrayDeque<>()));
    }
}
