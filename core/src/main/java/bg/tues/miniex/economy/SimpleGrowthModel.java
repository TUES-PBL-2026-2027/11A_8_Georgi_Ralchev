package bg.tues.miniex.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.random.RandomGenerator;

/** Печалбата е тази от миналото тримесечие, променена с ръста на компанията и на сектора ѝ. */
public final class SimpleGrowthModel implements EarningsModel {

    // Без нея компания с нулева печалба никога не би могла да се съвземе.
    private static final BigDecimal SMALLEST_BASE = new BigDecimal("0.01");

    @Override
    public BigDecimal expectedEps(Company company, Sector sector) {
        return grow(company.lastEps(), trend(company, sector));
    }

    @Override
    public BigDecimal actualEps(Company company, Sector sector, BigDecimal eventEffect, RandomGenerator random) {
        BigDecimal luck = BigDecimal.valueOf(random.nextGaussian()).multiply(company.volatility());
        return grow(company.lastEps(), trend(company, sector).add(luck).add(eventEffect));
    }

    private static BigDecimal trend(Company company, Sector sector) {
        return company.growth().add(sector.growth());
    }

    /** Ръстът се смята върху числото без знака, за да намалява загубата, вместо да я увеличава. */
    private static BigDecimal grow(BigDecimal eps, BigDecimal rate) {
        BigDecimal base = eps.abs().max(SMALLEST_BASE);
        return eps.add(base.multiply(rate)).setScale(QuarterReport.EPS_SCALE, RoundingMode.HALF_UP);
    }
}
