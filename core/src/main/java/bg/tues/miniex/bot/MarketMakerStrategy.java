package bg.tues.miniex.bot;

import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Държи едновременно оферта за покупка и за продажба, за да има винаги с кого да се търгува. Печели от разликата
 * между двете цени. Когато събере твърде много акции, сваля и двете цени, а когато му останат малко, ги вдига.
 *
 * @param spread       разликата между двете цени като част от цената, например 0.01 за 1%
 * @param portion      по колко акции предлага от всяка страна
 * @param targetShares колко акции иска да държи
 * @param tolerance    при колко акции над или под целта цените са изместени най-много
 * @param maxShift     най-голямото изместване, например 0.05 за 5%
 */
public record MarketMakerStrategy(BigDecimal spread, long portion, long targetShares, long tolerance,
                                  BigDecimal maxShift) implements BotStrategy {

    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    public MarketMakerStrategy {
        requirePart(spread, "spread");
        requirePart(maxShift, "maxShift");
        if (portion <= 0 || targetShares < 0 || tolerance <= 0) {
            throw new IllegalArgumentException("invalid share counts: portion " + portion + ", target "
                    + targetShares + ", tolerance " + tolerance);
        }
    }

    @Override
    public List<OrderRequest> decide(MarketView market) {
        long shares = market.availableShares();
        BigDecimal center = market.lastPrice().amount().multiply(BigDecimal.ONE.subtract(shift(shares)));
        BigDecimal halfSpread = center.multiply(spread).divide(TWO);
        // Закръгляме навън, за да не се слеят двете цени при евтина акция.
        Money bid = new Money(center.subtract(halfSpread).setScale(2, RoundingMode.DOWN));
        Money ask = new Money(center.add(halfSpread).setScale(2, RoundingMode.UP));

        List<OrderRequest> orders = new ArrayList<>();
        if (bid.isPositive()) {
            addOrder(orders, market, Side.BUY, bid, market.affordableShares(bid));
        }
        addOrder(orders, market, Side.SELL, ask, shares);
        return orders;
    }

    /** Каква част от цената да свали. Отрицателно, когато акциите не стигат и цената трябва да се вдигне. */
    private BigDecimal shift(long shares) {
        long excess = Math.clamp(shares - targetShares, -tolerance, tolerance);
        return maxShift.multiply(BigDecimal.valueOf(excess))
                .divide(BigDecimal.valueOf(tolerance), MathContext.DECIMAL64);
    }

    private void addOrder(List<OrderRequest> orders, MarketView market, Side side, Money price, long possible) {
        long quantity = Math.min(portion, possible);
        if (quantity > 0) {
            orders.add(OrderRequest.limit(market.company(), side, quantity, price));
        }
    }

    private static void requirePart(BigDecimal value, String name) {
        if (value.signum() <= 0 || value.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException(name + " must be in (0, 1): " + value);
        }
    }
}
