package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void addsWithoutRoundingErrors() {
        // С double резултатът би бил 0.30000000000000004.
        assertThat(Money.of("0.10").plus(Money.of("0.20"))).isEqualTo(Money.of("0.30"));
    }

    @Test
    void subtractsAndMultiplies() {
        assertThat(Money.of("100.00").minus(Money.of("0.01"))).isEqualTo(Money.of("99.99"));
        assertThat(Money.of("12.34").times(100)).isEqualTo(Money.of("1234.00"));
    }

    @Test
    void sameAmountWrittenDifferentlyIsEqual() {
        assertThat(Money.of("5")).isEqualTo(Money.of("5.00")).hasSameHashCodeAs(Money.of("5.00"));
    }

    @Test
    void rejectsFractionsOfACent() {
        assertThatThrownBy(() -> Money.of("1.005")).isInstanceOf(ArithmeticException.class);
    }

    @Test
    void comparesByAmount() {
        assertThat(Money.of("9.50")).isLessThan(Money.of("10.00"));
        assertThat(Money.ZERO.isPositive()).isFalse();
        assertThat(Money.of("0.01").isPositive()).isTrue();
    }
}
