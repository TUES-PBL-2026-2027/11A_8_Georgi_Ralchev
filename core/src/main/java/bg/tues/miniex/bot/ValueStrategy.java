package bg.tues.miniex.bot;

import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Купува, когато акцията е доста под справедливата си цена, и продава, когато е доста над нея. Докато цената е между
 * двете граници, офертите му чакат на тях и спират балоните и сривовете.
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
        BigDecimal fairPrice = market.fairPrice().amount();
        Money cheap = new Money(
                fairPrice.multiply(BigDecimal.ONE.subtract(margin)).setScale(2, RoundingMode.DOWN));
        Money expensive = new Money(fairPrice.multiply(BigDecimal.ONE.add(margin)).setScale(2, RoundingMode.UP));
        // Ако някой вече предлага по-добра цена от нашата граница, взимаме нея.
        Money buyAt = market.bestPrice(Side.SELL).filter(ask -> ask.compareTo(cheap) < 0).orElse(cheap);
        Money sellAt = market.bestPrice(Side.BUY).filter(bid -> bid.compareTo(expensive) > 0).orElse(expensive);

        List<OrderRequest> orders = new ArrayList<>(market.order(Side.BUY, portion, buyAt));
        orders.addAll(market.order(Side.SELL, portion, sellAt));
        return orders;
    }
}
