package bg.tues.miniex.engine;

import java.util.Optional;

/** Заявка за поръчка, преди борсата да ѝ даде номер. Без лимитна цена е market поръчка. */
public record OrderRequest(CompanyId company, Side side, long quantity, Optional<Money> limitPrice) {

    public OrderRequest {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive: " + quantity);
        }
        if (limitPrice.isPresent() && !limitPrice.get().isPositive()) {
            throw new IllegalArgumentException("limit price must be positive: " + limitPrice.get());
        }
    }

    public static OrderRequest limit(CompanyId company, Side side, long quantity, Money limitPrice) {
        return new OrderRequest(company, side, quantity, Optional.of(limitPrice));
    }

    public static OrderRequest market(CompanyId company, Side side, long quantity) {
        return new OrderRequest(company, side, quantity, Optional.empty());
    }

    public Order toOrder(OrderId id, ParticipantId participant) {
        if (limitPrice.isPresent()) {
            return new LimitOrder(id, participant, company, side, quantity, limitPrice.get());
        }
        return new MarketOrder(id, participant, company, side, quantity);
    }
}
