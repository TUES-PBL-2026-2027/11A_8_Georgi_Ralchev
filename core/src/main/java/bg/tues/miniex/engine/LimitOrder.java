package bg.tues.miniex.engine;

import java.util.Objects;

/** „Купувам най-много на тази цена“ или „продавам най-малко на тази цена“. */
public final class LimitOrder extends Order {

    private final Money limitPrice;

    public LimitOrder(OrderId id, ParticipantId participant, CompanyId company, Side side,
                      long quantity, Money limitPrice) {
        super(id, participant, company, side, quantity);
        Objects.requireNonNull(limitPrice, "limitPrice");
        if (!limitPrice.isPositive()) {
            throw new IllegalArgumentException("limit price must be positive: " + limitPrice);
        }
        this.limitPrice = limitPrice;
    }

    @Override
    public boolean canTradeAt(Money price) {
        int comparison = price.compareTo(limitPrice);
        return side() == Side.BUY ? comparison <= 0 : comparison >= 0;
    }

    public Money limitPrice() {
        return limitPrice;
    }
}
