package bg.tues.miniex.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Таксата, която борсата взима от всяка страна на сделката, като част от стойността ѝ. */
public record Commission(BigDecimal rate) {

    public Commission {
        if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("commission rate must be in [0, 1): " + rate);
        }
    }

    /**
     * Закръгля надолу. Така сборът от комисионите по части никога не надхвърля комисионата за цялата поръчка,
     * която е била заключена предварително.
     */
    public Money on(Money value) {
        return new Money(value.amount().multiply(rate).setScale(2, RoundingMode.DOWN));
    }

    public Money addTo(Money value) {
        return value.plus(on(value));
    }

    /** Колко акции на тази цена могат да се платят с дадените пари, заедно с комисионата. */
    public long affordableShares(Money cash, Money price) {
        BigDecimal priceWithFee = price.amount().multiply(BigDecimal.ONE.add(rate));
        return cash.amount().divideToIntegralValue(priceWithFee).longValueExact();
    }
}
