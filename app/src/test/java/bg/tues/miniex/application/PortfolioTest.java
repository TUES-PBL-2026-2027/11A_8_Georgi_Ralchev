package bg.tues.miniex.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Играчът е започнал с 1000.00. Последната цена на NOVA е 12.00. */
class PortfolioTest {

    private static final Position NOTHING = Position.empty(new CompanyId(1), "NOVA", Money.of("12.00"));

    @Test
    void averagePriceWeighsEveryPurchase() {
        // 10 x 10.00 и 30 x 14.00 са общо 520.00 за 40 акции.
        Position position = NOTHING.buy(10, Money.of("10.00")).buy(30, Money.of("14.00"));

        assertThat(position.averagePrice()).isEqualTo(Money.of("13.00"));
        assertThat(position.value()).isEqualTo(Money.of("480.00"));
        assertThat(position.profit()).isEqualTo(Money.of("-40.00"));
    }

    @Test
    void sellingKeepsTheAveragePriceOfTheRest() {
        Position position = NOTHING.buy(10, Money.of("10.00")).buy(30, Money.of("14.00")).sell(25);

        assertThat(position.quantity()).isEqualTo(15);
        assertThat(position.averagePrice()).isEqualTo(Money.of("13.00"));
    }

    @Test
    void buyingAgainAfterSellingEverythingStartsFromZero() {
        Position position = NOTHING.buy(10, Money.of("10.00")).sell(10).buy(5, Money.of("11.00"));

        assertThat(position.averagePrice()).isEqualTo(Money.of("11.00"));
        assertThat(position.profit()).isEqualTo(Money.of("5.00"));
        assertThatIllegalArgumentException().isThrownBy(() -> position.sell(6));
    }

    @Test
    void netWorthIsCashAndShares() {
        // Платил е 100.00 и 0.10 комисиона за 10 акции, които вече струват 120.00.
        Portfolio portfolio = new Portfolio(Money.of("1000.00"), Money.of("899.90"), Money.ZERO,
                List.of(NOTHING.buy(10, Money.of("10.00"))));

        assertThat(portfolio.netWorth()).isEqualTo(Money.of("1019.90"));
        assertThat(portfolio.profit()).isEqualTo(Money.of("19.90"));
    }
}
