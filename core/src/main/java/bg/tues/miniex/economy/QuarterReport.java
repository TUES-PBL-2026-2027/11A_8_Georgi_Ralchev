package bg.tues.miniex.economy;

import bg.tues.miniex.engine.CompanyId;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Отчетът на една компания за едно тримесечие. EPS е печалбата на една акция. */
public record QuarterReport(CompanyId company, int quarter, BigDecimal expectedEps, BigDecimal actualEps,
                            BigDecimal dividendPerShare) {

    static final int EPS_SCALE = 4;

    public QuarterReport {
        Objects.requireNonNull(company, "company");
        Objects.requireNonNull(expectedEps, "expectedEps");
        Objects.requireNonNull(actualEps, "actualEps");
        Objects.requireNonNull(dividendPerShare, "dividendPerShare");
    }

    /**
     * С каква част резултатът се различава от очакването: 0.10 значи 10% над него, -0.10 значи 10% под него.
     * Цената вече съдържа очакването, затова новината е само разликата, а не самата печалба.
     */
    public BigDecimal surprise() {
        BigDecimal difference = actualEps.subtract(expectedEps);
        if (expectedEps.signum() == 0) {
            // От нула не може да се сметне процент, затова всяка разлика се брои за 100%.
            return BigDecimal.valueOf(difference.signum());
        }
        // Делим на числото без знака: по-малка загуба от очакваната е добра новина.
        return difference.divide(expectedEps.abs(), EPS_SCALE, RoundingMode.HALF_UP);
    }
}
