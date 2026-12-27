package bg.tues.miniex.bot;

import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.LongStream;

/**
 * Купува, когато акцията е доста под справедливата си цена, и продава, когато е доста над нея.
 *
 * @param margin  колко голяма трябва да е разликата, например 0.10 за 10%
 * @param portion най-много колко акции наведнъж, за да не си развали сам цената
 */
public record ValueStrategy(BigDecimal margin, long portion) implements BotStrategy {

    public ValueStrategy {
        if (margin.signum() <= 0 || margin.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("margin must be in (0, 1): " + margin);
        }
        if (portion <= 0) {
            throw new IllegalArgumentException("portion must be positive: " + portion);
        }
    }

    @Override
    public List<OrderRequest> decide(MarketView market) {
        Money ask = market.bestPrice(Side.SELL).filter(price -> isCheap(price, market.fairPrice())).orElse(null);
        if (ask != null) {
            return order(market, Side.BUY, ask, market.affordableShares(ask));
        }
        Money bid = market.bestPrice(Side.BUY).filter(price -> isExpensive(price, market.fairPrice())).orElse(null);
        if (bid != null) {
            return order(market, Side.SELL, bid, market.availableShares());
        }
        return List.of();
    }

    private boolean isCheap(Money price, Money fairPrice) {
        return price.amount().compareTo(fairPrice.amount().multiply(BigDecimal.ONE.subtract(margin))) <= 0;
    }

    private boolean isExpensive(Money price, Money fairPrice) {
        return price.amount().compareTo(fairPrice.amount().multiply(BigDecimal.ONE.add(margin))) >= 0;
    }

    /** Взима само чакащото на най-добрата цена. Така поръчката се изпълнява веднага и цяла и не остава в книгата. */
    private List<OrderRequest> order(MarketView market, Side side, Money price, long possible) {
        long offered = market.quantityAt(side.opposite(), price);
        long quantity = LongStream.of(portion, offered, possible).min().orElseThrow();
        return quantity > 0 ? List.of(OrderRequest.limit(market.company(), side, quantity, price)) : List.of();
    }
}
