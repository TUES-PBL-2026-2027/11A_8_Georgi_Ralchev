package bg.tues.miniex.engine;

/** „Искам веднага, на каквато цена има.“ */
public final class MarketOrder extends Order {

    public MarketOrder(OrderId id, ParticipantId participant, CompanyId company, Side side, long quantity) {
        super(id, participant, company, side, quantity);
    }

    @Override
    public boolean canTradeAt(Money price) {
        return true;
    }
}
