package bg.tues.miniex.application;

import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Акциите на един играч в една компания и колко е платил за тях.
 *
 * @param cost платеното за акциите, които още държи, без комисионите
 */
public record Position(CompanyId company, String ticker, long quantity, BigDecimal cost, Money lastPrice) {

    private static final int COST_SCALE = 10;

    public static Position empty(CompanyId company, String ticker, Money lastPrice) {
        return new Position(company, ticker, 0, BigDecimal.ZERO, lastPrice);
    }

    public Position buy(long bought, Money price) {
        return new Position(company, ticker, quantity + bought, cost.add(price.times(bought).amount()), lastPrice);
    }

    /** Продажбата не променя средната цена на останалите акции, а само намалява платеното пропорционално. */
    public Position sell(long sold) {
        if (sold > quantity) {
            throw new IllegalArgumentException("cannot sell " + sold + " of " + quantity);
        }
        BigDecimal left = cost.multiply(BigDecimal.valueOf(quantity - sold))
                .divide(BigDecimal.valueOf(quantity), COST_SCALE, RoundingMode.HALF_UP);
        return new Position(company, ticker, quantity - sold, left, lastPrice);
    }

    public Money averagePrice() {
        return quantity == 0 ? Money.ZERO
                : new Money(cost.divide(BigDecimal.valueOf(quantity), 2, RoundingMode.HALF_UP));
    }

    public Money value() {
        return lastPrice.times(quantity);
    }

    /** Колко би спечелил, ако можеше да продаде всичко на последната цена. */
    public Money profit() {
        return value().minus(new Money(cost.setScale(2, RoundingMode.HALF_UP)));
    }
}
