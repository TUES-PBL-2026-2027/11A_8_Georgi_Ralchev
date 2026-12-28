package bg.tues.miniex.bot;

import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.random.RandomGenerator;

/** Пуска малки случайни поръчки около текущата цена. Така има движение и когато няма новини. */
public final class NoiseStrategy implements BotStrategy {

    private final RandomGenerator random;
    private final BigDecimal maxDistance;
    private final long maxQuantity;

    /** @param maxDistance колко най-много да е далеч цената му от последната, например 0.01 за 1% */
    public NoiseStrategy(RandomGenerator random, BigDecimal maxDistance, long maxQuantity) {
        if (maxDistance.signum() <= 0 || maxDistance.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("maxDistance must be in (0, 1): " + maxDistance);
        }
        if (maxQuantity <= 0) {
            throw new IllegalArgumentException("maxQuantity must be positive: " + maxQuantity);
        }
        this.random = random;
        this.maxDistance = maxDistance;
        this.maxQuantity = maxQuantity;
    }

    @Override
    public List<OrderRequest> decide(MarketView market) {
        Side side = random.nextBoolean() ? Side.BUY : Side.SELL;
        Money price = priceAround(market.lastPrice());
        long wanted = random.nextLong(1, maxQuantity + 1);
        return market.order(side, wanted, price);
    }

    private Money priceAround(Money lastPrice) {
        BigDecimal distance = maxDistance.multiply(BigDecimal.valueOf(random.nextDouble(-1, 1)));
        return new Money(lastPrice.amount().multiply(BigDecimal.ONE.add(distance)).setScale(2, RoundingMode.HALF_UP));
    }
}
