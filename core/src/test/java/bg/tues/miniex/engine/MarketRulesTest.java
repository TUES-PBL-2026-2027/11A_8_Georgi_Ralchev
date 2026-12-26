package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MarketRulesTest {

    @Test
    void commissionIsAShareOfTheValueRoundedDown() {
        Commission commission = new Commission(new BigDecimal("0.0010"));

        assertThat(commission.on(Money.of("485.00"))).isEqualTo(Money.of("0.48"));
        assertThat(commission.addTo(Money.of("1000.00"))).isEqualTo(Money.of("1001.00"));
    }

    @Test
    void priceBandIncludesItsEdges() {
        PriceBand band = new PriceBand(new BigDecimal("0.20"));
        Money last = Money.of("10.00");

        assertThat(band.allows(Money.of("8.00"), last)).isTrue();
        assertThat(band.allows(Money.of("12.00"), last)).isTrue();
        assertThat(band.allows(Money.of("7.99"), last)).isFalse();
        assertThat(band.allows(Money.of("12.01"), last)).isFalse();
    }
}
