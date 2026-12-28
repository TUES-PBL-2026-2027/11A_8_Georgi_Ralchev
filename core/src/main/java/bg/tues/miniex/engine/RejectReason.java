package bg.tues.miniex.engine;

public enum RejectReason {
    UNKNOWN_COMPANY,
    UNKNOWN_ORDER,
    PRICE_OUT_OF_BAND,
    NOT_ENOUGH_CASH,
    NOT_ENOUGH_SHARES,
    WOULD_TRADE_WITH_SELF,
    MARKET_CLOSED
}
