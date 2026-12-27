package bg.tues.miniex.economy;

import static org.assertj.core.api.Assertions.assertThat;

import bg.tues.miniex.engine.CompanyId;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.SplittableRandom;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

/** Компания с 3% собствен ръст в сектор, който расте с 2% при подем и се свива с 4% при рецесия. */
class SimpleGrowthModelTest {

    private static final BigDecimal NO_EVENT = BigDecimal.ZERO;

    private final SimpleGrowthModel model = new SimpleGrowthModel();
    private final RandomGenerator random = new SplittableRandom(1);

    @Test
    void marketExpectsGrowthOfTheCompanyAndOfItsSector() {
        assertThat(model.expectedEps(company("1.00", "0.10"), sector(SectorCycle.EXPANSION)))
                .isEqualByComparingTo("1.05");
        assertThat(model.expectedEps(company("1.00", "0.10"), sector(SectorCycle.RECESSION)))
                .isEqualByComparingTo("0.99");
    }

    @Test
    void withoutLuckAndEventsTheResultIsWhatWasExpected() {
        assertThat(actual(company("1.00", "0"), NO_EVENT)).isEqualByComparingTo("1.05");
    }

    @Test
    void eventChangesTheResultButNotTheExpectation() {
        assertThat(actual(company("1.00", "0"), new BigDecimal("-0.20"))).isEqualByComparingTo("0.85");
    }

    @Test
    void growthMakesALossSmaller() {
        assertThat(actual(company("-1.00", "0"), NO_EVENT)).isEqualByComparingTo("-0.95");
    }

    @Test
    void companyWithoutProfitCanRecover() {
        assertThat(actual(company("0", "0"), new BigDecimal("0.50"))).isPositive();
    }

    @Test
    void luckIsFairAndAsLargeAsTheVolatility() {
        int quarters = 20_000;
        double[] luck = new double[quarters];
        for (int i = 0; i < quarters; i++) {
            luck[i] = actual(company("1.00", "0.10"), NO_EVENT).doubleValue() - 1.05;
        }
        double mean = Arrays.stream(luck).average().orElseThrow();
        double deviation = Math.sqrt(Arrays.stream(luck).map(x -> x * x).average().orElseThrow());

        assertThat(mean).isBetween(-0.005, 0.005);
        assertThat(deviation).isBetween(0.095, 0.105);
    }

    private BigDecimal actual(Company company, BigDecimal eventEffect) {
        return model.actualEps(company, sector(SectorCycle.EXPANSION), eventEffect, random);
    }

    private static Company company(String lastEps, String volatility) {
        return new Company(new CompanyId(1), new SectorId(1), new BigDecimal("0.03"), new BigDecimal(volatility),
                BigDecimal.ZERO, Collections.nCopies(4, new BigDecimal(lastEps)), BigDecimal.ZERO);
    }

    private static Sector sector(SectorCycle cycle) {
        return new Sector(new SectorId(1), cycle, new BigDecimal("0.02"), new BigDecimal("-0.04"), BigDecimal.ZERO,
                BigDecimal.TEN);
    }
}
