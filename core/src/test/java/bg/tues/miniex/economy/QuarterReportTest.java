package bg.tues.miniex.economy;

import static org.assertj.core.api.Assertions.assertThat;

import bg.tues.miniex.engine.CompanyId;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class QuarterReportTest {

    @Test
    void resultAboveExpectationIsAPositiveSurprise() {
        assertThat(report("1.00", "1.10").surprise()).isEqualByComparingTo("0.10");
    }

    @Test
    void resultEqualToExpectationIsNoSurprise() {
        assertThat(report("1.00", "1.00").surprise()).isEqualByComparingTo("0");
    }

    @Test
    void profitBelowExpectationIsANegativeSurprise() {
        assertThat(report("1.20", "1.00").surprise()).isEqualByComparingTo("-0.1667");
    }

    @Test
    void smallerLossThanExpectedIsAPositiveSurprise() {
        assertThat(report("-1.00", "-0.50").surprise()).isEqualByComparingTo("0.50");
    }

    @Test
    void anyDifferenceFromZeroCountsAsWhole() {
        assertThat(report("0", "0.10").surprise()).isEqualByComparingTo("1");
        assertThat(report("0", "-0.10").surprise()).isEqualByComparingTo("-1");
        assertThat(report("0", "0").surprise()).isEqualByComparingTo("0");
    }

    private static QuarterReport report(String expected, String actual) {
        return new QuarterReport(new CompanyId(1), 1, new BigDecimal(expected), new BigDecimal(actual),
                BigDecimal.ZERO);
    }
}
