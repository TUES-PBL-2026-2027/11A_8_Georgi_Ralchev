package bg.tues.miniex.engine;

/** Сключена сделка между една покупка и една продажба. */
public record Trade(CompanyId company, OrderId buyOrder, OrderId sellOrder, Money price, long quantity) {
}
