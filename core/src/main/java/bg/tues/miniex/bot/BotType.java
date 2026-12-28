package bg.tues.miniex.bot;

import java.math.BigDecimal;
import java.util.random.RandomGenerator;

/** Видовете ботове и настройките им за компания с 10 000 акции. */
public enum BotType {
    MARKET_MAKER,
    VALUE,
    TREND,
    NOISE;

    /**
     * Порцията на бота за стойност е по-голяма от сбора на останалите. Иначе те биха изяли офертата му и цената би
     * минала през нея.
     */
    public BotStrategy strategy(RandomGenerator random) {
        return switch (this) {
            case MARKET_MAKER -> new MarketMakerStrategy(part("0.01"), 40, 4000, 1000, part("0.05"));
            case VALUE -> new ValueStrategy(part("0.10"), 100);
            case TREND -> new TrendStrategy(part("0.02"), 20);
            case NOISE -> new NoiseStrategy(random, part("0.01"), 10);
        };
    }

    private static BigDecimal part(String value) {
        return new BigDecimal(value);
    }
}
