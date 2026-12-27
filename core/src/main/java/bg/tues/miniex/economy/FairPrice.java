package bg.tues.miniex.economy;

import bg.tues.miniex.engine.Money;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Колко би трябвало да струва една акция според бизнеса на компанията, а не според борсата. */
public final class FairPrice {

    static final int QUARTERS_IN_YEAR = 4;

    private FairPrice() {
    }

    /**
     * Справедлива цена = P/E × печалбата на акция за последната година + парите на акция.
     *
     * @param fairPe       колко годишни печалби е нормално да се платят за компания от този сектор
     * @param lastYearEps  печалбата на акция от последните четири отчета
     * @param cashPerShare неразпределените пари на компанията за една акция
     */
    public static Money of(BigDecimal fairPe, List<BigDecimal> lastYearEps, BigDecimal cashPerShare) {
        if (lastYearEps.size() != QUARTERS_IN_YEAR) {
            throw new IllegalArgumentException("a year has 4 quarters, got " + lastYearEps.size());
        }
        BigDecimal yearlyEps = lastYearEps.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        // При годишна загуба бизнесът не струва нищо, но парите в касата остават.
        BigDecimal business = fairPe.multiply(yearlyEps.max(BigDecimal.ZERO));
        return new Money(business.add(cashPerShare).setScale(2, RoundingMode.HALF_UP));
    }
}
