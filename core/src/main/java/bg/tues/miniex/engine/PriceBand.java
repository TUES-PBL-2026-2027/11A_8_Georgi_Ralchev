package bg.tues.miniex.engine;

import java.math.BigDecimal;

/** Ценови коридор: колко най-много може лимитът да се отдалечи от последната цена, например 0.20 за 20%. */
public record PriceBand(BigDecimal width) {

    public PriceBand {
        if (width.signum() <= 0) {
            throw new IllegalArgumentException("price band must be positive: " + width);
        }
    }

    public boolean allows(Money price, Money lastPrice) {
        BigDecimal distance = price.amount().subtract(lastPrice.amount()).abs();
        return distance.compareTo(lastPrice.amount().multiply(width)) <= 0;
    }
}
