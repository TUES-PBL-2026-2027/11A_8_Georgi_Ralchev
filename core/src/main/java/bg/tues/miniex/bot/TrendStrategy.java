package bg.tues.miniex.bot;

import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.util.List;

/**
 * Тръгва след движението: купува, когато цената е растяла напоследък, и продава, когато е падала. Не гледа колко
 * струва компанията, затова засилва движенията и от него идват балоните.
 *
 * @param threshold колко трябва да се е променила цената, например 0.02 за 2%
 * @param portion   най-много колко акции наведнъж
 */
public record TrendStrategy(BigDecimal threshold, long portion) implements BotStrategy {

    public TrendStrategy {
        if (threshold.signum() <= 0 || threshold.compareTo(BigDecimal.ONE) >= 0) {
            throw new IllegalArgumentException("threshold must be in (0, 1): " + threshold);
        }
        if (portion <= 0) {
            throw new IllegalArgumentException("portion must be positive: " + portion);
        }
    }

    @Override
    public List<OrderRequest> decide(MarketView market) {
        if (market.recentPrices().isEmpty()) {
            return List.of();
        }
        Money before = market.recentPrices().getFirst();
        BigDecimal change = market.lastPrice().minus(before).amount();
        if (change.abs().compareTo(before.amount().multiply(threshold)) < 0) {
            return List.of();
        }
        return market.takeBest(change.signum() > 0 ? Side.BUY : Side.SELL, portion);
    }
}
