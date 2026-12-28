package bg.tues.miniex.bot;

import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.Side;
import java.util.List;
import java.util.Optional;

/** Какво вижда един бот за една компания. Само за четене: оттук ботът не може да промени борсата. */
public final class MarketView {

    private final Exchange exchange;
    private final ParticipantId bot;
    private final CompanyId company;
    private final Money fairPrice;
    private final List<Money> recentPrices;

    /** @param recentPrices цената през последните няколко хода на ботовете, първо най-старата */
    public MarketView(Exchange exchange, ParticipantId bot, CompanyId company, Money fairPrice,
                      List<Money> recentPrices) {
        this.exchange = exchange;
        this.bot = bot;
        this.company = company;
        this.fairPrice = fairPrice;
        this.recentPrices = List.copyOf(recentPrices);
    }

    public CompanyId company() {
        return company;
    }

    /** Цената на последната сделка. */
    public Money lastPrice() {
        return exchange.lastPrice(company);
    }

    public Money fairPrice() {
        return fairPrice;
    }

    public List<Money> recentPrices() {
        return recentPrices;
    }

    /** Най-високата цена, на която някой купува, или най-ниската, на която някой продава. */
    public Optional<Money> bestPrice(Side side) {
        return side == Side.BUY ? exchange.book(company).bestBid() : exchange.book(company).bestAsk();
    }

    /** Колко акции може да продаде ботът: без тези, които вече чакат в друга негова поръчка. */
    public long availableShares() {
        return exchange.account(bot).availableShares(company);
    }

    /**
     * Поръчка за най-много {@code wanted} акции, намалена до това, което ботът може да плати или да продаде. Празна,
     * ако борсата не би приела цената.
     */
    List<OrderRequest> order(Side side, long wanted, Money price) {
        if (!price.isPositive() || !exchange.allowsPrice(company, price)) {
            return List.of();
        }
        long possible = side == Side.BUY ? exchange.affordableShares(bot, price) : availableShares();
        long quantity = Math.min(wanted, possible);
        return quantity > 0 ? List.of(OrderRequest.limit(company, side, quantity, price)) : List.of();
    }

    /**
     * Поръчка, която взима само чакащото на най-добрата цена отсреща. Така тя се изпълнява веднага и цяла и не остава
     * в книгата.
     */
    List<OrderRequest> takeBest(Side side, long wanted) {
        return bestPrice(side.opposite())
                .map(price -> order(side, Math.min(wanted, quantityAt(side.opposite(), price)), price))
                .orElse(List.of());
    }

    private long quantityAt(Side side, Money price) {
        return exchange.book(company).quantityAt(side, price);
    }
}
