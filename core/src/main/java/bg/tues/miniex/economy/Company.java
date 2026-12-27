package bg.tues.miniex.economy;

import bg.tues.miniex.engine.CompanyId;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Компанията като бизнес: колко печели, колко расте и колко раздава.
 *
 * @param growth       собствен ръст за тримесечие, отделно от ръста на сектора
 * @param volatility   колко непредсказуеми са резултатите
 * @param payoutRatio  каква част от печалбата се раздава като дивидент
 * @param lastEps      печалбата на акция от последния отчет
 * @param cashPerShare неразпределените пари на компанията за една акция
 */
public record Company(CompanyId id, SectorId sector, BigDecimal growth, BigDecimal volatility,
                      BigDecimal payoutRatio, BigDecimal lastEps, BigDecimal cashPerShare) {

    public Company {
        Objects.requireNonNull(lastEps, "lastEps");
        Objects.requireNonNull(cashPerShare, "cashPerShare");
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
        return new Company(id, sector, growth, volatility, payoutRatio, report.actualEps(),
                cashPerShare.add(kept).max(BigDecimal.ZERO));
    }
}
