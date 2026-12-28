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
import org.junit.jupiter.api.Test;

/** Последната цена е 33.00. Ботът иска 100 акции, разликата му е 2%, а при 50 акции отклонение мести цените с 5%. */
class MarketMakerStrategyTest {

    private static final CompanyId COMPANY = new CompanyId(1);
    private static final ParticipantId BOT = new ParticipantId(1);

    private final BotStrategy strategy =
            new MarketMakerStrategy(new BigDecimal("0.02"), 10, 100, 50, new BigDecimal("0.05"));

    @Test
    void offersBothSidesAroundThePrice() {
        assertThat(decide("33.00", "10000.00", 100)).containsExactly(buy(10, "32.67"), sell(10, "33.33"));
    }

    @Test
    void lowersBothPricesWhenItHasTooManyShares() {
        assertThat(decide("33.00", "10000.00", 125)).containsExactly(buy(10, "31.85"), sell(10, "32.50"));
        assertThat(decide("33.00", "10000.00", 150)).containsExactly(buy(10, "31.03"), sell(10, "31.67"));
    }

    @Test
    void raisesBothPricesWhenItHasTooFewShares() {
        assertThat(decide("33.00", "10000.00", 50)).containsExactly(buy(10, "34.30"), sell(10, "35.00"));
    }

    @Test
    void neverShiftsMoreThanTheMaximum() {
        assertThat(decide("33.00", "10000.00", 100_000)).isEqualTo(decide("33.00", "10000.00", 150));
    }

    @Test
    void onlyBuysWithoutSharesAndOnlySellsWithoutCash() {
        assertThat(decide("33.00", "10000.00", 0)).extracting(OrderRequest::side).containsExactly(Side.BUY);
        assertThat(decide("33.00", "0.00", 100)).extracting(OrderRequest::side).containsExactly(Side.SELL);
    }

    @Test
    void offersOnlyWhatItCanPayAndDeliver() {
        // 3 x 32.67 = 98.01 и 0.98 комисиона. За четвърта акция парите не стигат.
        assertThat(decide("33.00", "100.00", 100)).containsExactly(buy(3, "32.67"), sell(10, "33.33"));
        assertThat(decide("33.00", "10000.00", 4)).extracting(OrderRequest::quantity).containsExactly(10L, 4L);
    }

    @Test
    void keepsTheTwoPricesApartForACheapShare() {
        assertThat(decide("0.10", "10000.00", 100)).containsExactly(buy(10, "0.09"), sell(10, "0.11"));
    }

    @Test
    void offersNothingWhenEvenOneCentIsOutsideThePriceBand() {
        assertThat(decide("0.02", "10000.00", 100)).isEmpty();
    }

    @Test
    void refusesMeaninglessSettings() {
        BigDecimal part = new BigDecimal("0.05");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new MarketMakerStrategy(BigDecimal.ZERO, 10, 100, 50, part));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new MarketMakerStrategy(part, 10, 100, 50, BigDecimal.ONE));
        assertThatIllegalArgumentException().isThrownBy(() -> new MarketMakerStrategy(part, 0, 100, 50, part));
        assertThatIllegalArgumentException().isThrownBy(() -> new MarketMakerStrategy(part, 10, 100, 0, part));
    }

    private List<OrderRequest> decide(String lastPrice, String cash, long shares) {
        Exchange exchange =
                new Exchange(new Commission(new BigDecimal("0.01")), new PriceBand(new BigDecimal("0.20")));
        Account bot = new Account(BOT, Money.of(cash));
        if (shares > 0) {
            bot.addShares(COMPANY, shares);
        }
        exchange.open(bot);
        exchange.list(COMPANY, Money.of(lastPrice));
        return strategy.decide(new MarketView(exchange, BOT, COMPANY, Money.of("33.00"), List.of()));
    }

    private static OrderRequest buy(long quantity, String price) {
        return OrderRequest.limit(COMPANY, Side.BUY, quantity, Money.of(price));
    }

    private static OrderRequest sell(long quantity, String price) {
        return OrderRequest.limit(COMPANY, Side.SELL, quantity, Money.of(price));
    }
}
