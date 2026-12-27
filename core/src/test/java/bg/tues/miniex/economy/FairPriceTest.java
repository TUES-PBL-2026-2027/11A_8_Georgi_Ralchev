package bg.tues.miniex.economy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import bg.tues.miniex.engine.Money;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class FairPriceTest {

    @Test
    void isTheYearlyProfitTimesPePlusTheCash() {
        assertThat(fairPrice("15", "3.00", "0.50", "0.50", "0.50", "0.50")).isEqualTo(Money.of("33.00"));
    }

    @Test
    void addsUpFourDifferentQuarters() {
        // 22 × (0.50 + 0.51 + 0.52 + 0.61) + 4
        assertThat(fairPrice("22", "4", "0.50", "0.51", "0.52", "0.61")).isEqualTo(Money.of("51.08"));
    }

    @Test
    void fallsWhenABadQuarterReplacesAGoodOne() {
        Money before = fairPrice("15", "3.00", "0.50", "0.50", "0.50", "0.50");
        Money after = fairPrice("15", "3.00", "0.50", "0.50", "0.50", "0.30");

        assertThat(before.minus(after)).isEqualTo(Money.of("3.00"));
    }

    @Test
    void oneLosingQuarterOnlyLowersTheYear() {
        assertThat(fairPrice("10", "1", "0.50", "0.50", "0.50", "-0.50")).isEqualTo(Money.of("11.00"));
    }

    @Test
    void companyWithAYearlyLossIsWorthOnlyItsCash() {
        assertThat(fairPrice("15", "3.00", "-0.50", "-0.50", "0.10", "0.10")).isEqualTo(Money.of("3.00"));
    }

    @Test
    void roundsToTheNearestCent() {
        assertThat(fairPrice("1", "0.0050", "0.10", "0.10", "0.10", "0.10")).isEqualTo(Money.of("0.41"));
    }

    @Test
    void needsExactlyFourQuarters() {
        assertThatIllegalArgumentException().isThrownBy(() -> fairPrice("15", "3.00", "0.50", "0.50", "0.50"));
    }

    private static Money fairPrice(String pe, String cash, String... eps) {
        List<BigDecimal> lastYear = Arrays.stream(eps).map(BigDecimal::new).toList();
        return FairPrice.of(new BigDecimal(pe), lastYear, new BigDecimal(cash));
    }
}
