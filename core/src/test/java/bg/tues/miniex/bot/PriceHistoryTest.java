package bg.tues.miniex.bot;

import static org.assertj.core.api.Assertions.assertThat;

import bg.tues.miniex.engine.CompanyId;
import bg.tues.miniex.engine.Money;
import org.junit.jupiter.api.Test;

class PriceHistoryTest {

    private static final CompanyId COMPANY = new CompanyId(1);

    @Test
    void keepsOnlyTheLastPricesOfEachCompany() {
        PriceHistory history = new PriceHistory(2);
        history.add(COMPANY, Money.of("1.00"));
        history.add(COMPANY, Money.of("2.00"));
        history.add(COMPANY, Money.of("3.00"));

        assertThat(history.of(COMPANY)).containsExactly(Money.of("2.00"), Money.of("3.00"));
        assertThat(history.of(new CompanyId(2))).isEmpty();
    }
}
