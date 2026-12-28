package bg.tues.miniex.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import bg.tues.miniex.engine.Account;
import bg.tues.miniex.engine.Commission;
import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Exchange;
import bg.tues.miniex.engine.Money;
import bg.tues.miniex.engine.OrderId;
import bg.tues.miniex.engine.OrderRequest;
import bg.tues.miniex.engine.ParticipantId;
import bg.tues.miniex.engine.PriceBand;
import bg.tues.miniex.engine.Side;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Последната цена е 10.00. Някой купува на 9.90 и друг продава на 10.10. Ботът тръгва след движение от 2%. */
class TrendStrategyTest {

    private static final CompanyId COMPANY = new CompanyId(1);
    private static final ParticipantId BOT = new ParticipantId(1);
    private static final ParticipantId OTHER = new ParticipantId(2);

    private final BotStrategy strategy = new TrendStrategy(new BigDecimal("0.02"), 5);
    private final Exchange exchange =
            new Exchange(new Commission(new BigDecimal("0.01")), new PriceBand(new BigDecimal("0.20")));

    @BeforeEach
    void openMarket() {
        for (ParticipantId participant : List.of(BOT, OTHER)) {
            Account account = new Account(participant, Money.of("1000.00"));
            account.addShares(COMPANY, 50);
            exchange.open(account);
        }
        exchange.list(COMPANY, Money.of("10.00"));
        exchange.place(request(Side.BUY, 20, "9.90").toOrder(new OrderId(1), OTHER));
        exchange.place(request(Side.SELL, 20, "10.10").toOrder(new OrderId(2), OTHER));
    }

    @Test
    void buysAfterARise() {
        assertThat(decide("9.50", "9.70")).containsExactly(request(Side.BUY, 5, "10.10"));
    }

    @Test
    void sellsAfterAFall() {
        assertThat(decide("10.50", "10.20")).containsExactly(request(Side.SELL, 5, "9.90"));
    }

    @Test
    void waitsWhenThePriceHardlyMoved() {
        assertThat(decide("10.00")).isEmpty();
        assertThat(decide("9.81")).isEmpty();
        assertThat(decide("10.20")).isEmpty();
    }

    @Test
    void comparesOnlyWithTheOldestPrice() {
        assertThat(decide("10.00", "9.00", "12.00")).isEmpty();
    }

    @Test
    void waitsUntilThereIsAHistory() {
        assertThat(decide()).isEmpty();
    }

    @Test
    void doesNotCareWhatTheCompanyIsWorth() {
        // Справедливата цена е 1.00, но щом цената расте, той купува.
        assertThat(strategy.decide(new MarketView(exchange, BOT, COMPANY, Money.of("1.00"),
                List.of(Money.of("9.00"))))).containsExactly(request(Side.BUY, 5, "10.10"));
    }

    @Test
    void refusesMeaninglessSettings() {
        assertThatIllegalArgumentException().isThrownBy(() -> new TrendStrategy(BigDecimal.ZERO, 5));
        assertThatIllegalArgumentException().isThrownBy(() -> new TrendStrategy(new BigDecimal("0.02"), 0));
    }

    private List<OrderRequest> decide(String... recentPrices) {
        return strategy.decide(new MarketView(exchange, BOT, COMPANY, Money.of("10.00"),
                Arrays.stream(recentPrices).map(Money::of).toList()));
    }

    private static OrderRequest request(Side side, long quantity, String price) {
        return OrderRequest.limit(COMPANY, side, quantity, Money.of(price));
    }
}
