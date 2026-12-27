package bg.tues.miniex.economy;

import bg.tues.miniex.engine.CompanyId;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Компанията като бизнес: колко печели, колко расте и колко раздава.
 *
 * @param growth       собствен ръст за тримесечие, отделно от ръста на сектора
 * @param volatility   колко непредсказуеми са резултатите
 * @param payoutRatio  каква част от печалбата се раздава като дивидент
 * @param lastYearEps  печалбата на акция от последните четири отчета, първо най-старата
 * @param cashPerShare неразпределените пари на компанията за една акция
 */
public record Company(CompanyId id, SectorId sector, BigDecimal growth, BigDecimal volatility,
                      BigDecimal payoutRatio, List<BigDecimal> lastYearEps, BigDecimal cashPerShare) {

    public Company {
        lastYearEps = List.copyOf(lastYearEps);
        if (lastYearEps.size() != FairPrice.QUARTERS_IN_YEAR) {
            throw new IllegalArgumentException("a year has 4 quarters, got " + lastYearEps.size());
        }
        Objects.requireNonNull(cashPerShare, "cashPerShare");
    }

    public BigDecimal lastEps() {
        return lastYearEps.getLast();
    }

    /** При загуба няма какво да се раздава. */
    BigDecimal dividendFor(BigDecimal eps) {
        return eps.signum() > 0
                ? eps.multiply(payoutRatio).setScale(QuarterReport.EPS_SCALE, RoundingMode.DOWN)
                : BigDecimal.ZERO;
    }

    /** Нераздадената печалба остава в компанията, а загубата се покрива от парите ѝ, докато ги има. */
    Company after(QuarterReport report) {
        BigDecimal kept = report.actualEps().subtract(report.dividendPerShare());
        List<BigDecimal> newYear = Stream.concat(lastYearEps.stream().skip(1), Stream.of(report.actualEps())).toList();
        return new Company(id, sector, growth, volatility, payoutRatio, newYear,
                cashPerShare.add(kept).max(BigDecimal.ZERO));
    }
}
