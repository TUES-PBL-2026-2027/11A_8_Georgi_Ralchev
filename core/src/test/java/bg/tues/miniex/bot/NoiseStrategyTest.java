package bg.tues.miniex.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.Commission;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.PriceBand;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.util.List;
import java.util.SplittableRandom;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Последната цена е 100.00. Ботът пуска по 1 до 5 акции на най-много 1% от нея. */
class NoiseStrategyTest {

    private static final CompanyId COMPANY = new CompanyId(1);
    private static final ParticipantId BOT = new ParticipantId(1);

    @Test
    void tradesBothWaysInSmallOrdersNearThePrice() {
        List<OrderRequest> orders = thousandDecisions(1, "10000.00", 100);

        assertThat(orders).hasSize(1000);
        assertThat(orders).filteredOn(order -> order.side() == Side.BUY).hasSizeBetween(450, 550);
        assertThat(orders).extracting(OrderRequest::quantity).containsOnly(1L, 2L, 3L, 4L, 5L);
        assertThat(orders).allSatisfy(order -> assertThat(order.limitPrice().orElseThrow())
                .isBetween(Money.of("99.00"), Money.of("101.00")));
    }

    @Test
    void sameSeedGivesTheSameOrders() {
        assertThat(thousandDecisions(1, "10000.00", 100)).isEqualTo(thousandDecisions(1, "10000.00", 100));
        assertThat(thousandDecisions(2, "10000.00", 100)).isNotEqualTo(thousandDecisions(1, "10000.00", 100));
    }

    @Test
    void neverOffersWhatItDoesNotHave() {
        List<OrderRequest> orders = thousandDecisions(1, "250.00", 1);

        assertThat(orders).filteredOn(order -> order.side() == Side.SELL)
                .extracting(OrderRequest::quantity).containsOnly(1L);
        assertThat(orders).filteredOn(order -> order.side() == Side.BUY)
                .extracting(OrderRequest::quantity).containsOnly(1L, 2L);
    }

    @Test
    void refusesMeaninglessSettings() {
        SplittableRandom random = new SplittableRandom(1);
        assertThatIllegalArgumentException().isThrownBy(() -> new NoiseStrategy(random, BigDecimal.ONE, 5));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new NoiseStrategy(random, new BigDecimal("0.01"), 0));
    }

    private static List<OrderRequest> thousandDecisions(long seed, String cash, long shares) {
        Exchange exchange =
                new Exchange(new Commission(new BigDecimal("0.01")), new PriceBand(new BigDecimal("0.20")));
        Account bot = new Account(BOT, Money.of(cash));
        bot.addShares(COMPANY, shares);
        exchange.open(bot);
        exchange.list(COMPANY, Money.of("100.00"));
        MarketView market = new MarketView(exchange, BOT, COMPANY, Money.of("100.00"), List.of());
        BotStrategy strategy = new NoiseStrategy(new SplittableRandom(seed), new BigDecimal("0.01"), 5);
        return Stream.generate(() -> strategy.decide(market)).limit(1000).flatMap(List::stream).toList();
    }
}
