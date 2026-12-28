package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Купувачът има 1000.00 лв., продавачът 100 акции. Последната цена е 10.00, комисионата 1%, коридорът 20%. */
class ExchangeTest {

    private static final CompanyId COMPANY = new CompanyId(1);
    private static final ParticipantId BUYER = new ParticipantId(1);
    private static final ParticipantId SELLER = new ParticipantId(2);

    private final Exchange exchange =
            new Exchange(new Commission(new BigDecimal("0.01")), new PriceBand(new BigDecimal("0.20")));
    private final Account buyer = new Account(BUYER, Money.of("1000.00"));
    private final Account seller = new Account(SELLER, Money.ZERO);
    private long nextOrderId = 1;

    @BeforeEach
    void openMarket() {
        seller.addShares(COMPANY, 100);
        exchange.open(buyer);
        exchange.open(seller);
        exchange.list(COMPANY, Money.of("10.00"));
    }

    @Test
    void closedExchangeTakesNoMoreOrders() {
        exchange.place(limit(BUYER, Side.BUY, 60, "10.00"));
        assertThatIllegalStateException().as("something is still locked").isThrownBy(exchange::close);
        exchange.cancel(BUYER, exchange.waitingOrders().getFirst().id());

        exchange.close();

        assertThat(exchange.isClosed()).isTrue();
        assertThatExceptionOfType(OrderRejectedException.class)
                .isThrownBy(() -> exchange.place(limit(BUYER, Side.BUY, 60, "10.00")))
                .satisfies(rejected -> assertThat(rejected.reason()).isEqualTo(RejectReason.MARKET_CLOSED));
    }

    @Test
    void waitingBuyLocksValueAndCommission() {
        exchange.place(limit(BUYER, Side.BUY, 60, "10.10"));

        assertThat(buyer.reservedCash()).isEqualTo(Money.of("612.06"));
        assertThat(buyer.cash()).isEqualTo(Money.of("1000.00"));
    }

    @Test
    void buyerPaysTheTradePriceAndKeepsTheDifference() {
        exchange.place(limit(SELLER, Side.SELL, 60, "10.00"));

        exchange.place(limit(BUYER, Side.BUY, 60, "10.10"));

        assertThat(buyer.cash()).isEqualTo(Money.of("394.00"));
        assertThat(buyer.reservedCash()).isEqualTo(Money.ZERO);
        assertThat(buyer.shares(COMPANY)).isEqualTo(60);
        assertThat(seller.cash()).isEqualTo(Money.of("594.00"));
        assertThat(seller.shares(COMPANY)).isEqualTo(40);
    }

    @Test
    void everyCashMovementIsReported() {
        exchange.place(limit(SELLER, Side.SELL, 60, "10.00"));

        OrderExecution execution = exchange.place(limit(BUYER, Side.BUY, 60, "10.10"));

        Trade trade = execution.trades().getFirst();
        assertThat(execution.cashMovements()).containsExactlyInAnyOrder(
                new CashMovement(BUYER, Money.of("-600.00"), LedgerReason.TRADE_BUY, trade),
                new CashMovement(BUYER, Money.of("-6.00"), LedgerReason.COMMISSION, trade),
                new CashMovement(SELLER, Money.of("600.00"), LedgerReason.TRADE_SELL, trade),
                new CashMovement(SELLER, Money.of("-6.00"), LedgerReason.COMMISSION, trade));
    }

    @Test
    void partlyFilledBuyKeepsOnlyTheRestLocked() {
        exchange.place(limit(BUYER, Side.BUY, 60, "10.00"));

        exchange.place(limit(SELLER, Side.SELL, 20, "10.00"));

        assertThat(buyer.cash()).isEqualTo(Money.of("798.00"));
        assertThat(buyer.reservedCash()).isEqualTo(Money.of("404.00"));
    }

    @Test
    void waitingSellLocksShares() {
        exchange.place(limit(SELLER, Side.SELL, 70, "10.00"));

        assertThat(seller.availableShares(COMPANY)).isEqualTo(30);
        assertRejected(RejectReason.NOT_ENOUGH_SHARES, limit(SELLER, Side.SELL, 31, "10.00"));
    }

    @Test
    void cancelUnlocksEverythingAndOnlyTheOwnerCanCancel() {
        LimitOrder order = limit(BUYER, Side.BUY, 60, "10.00");
        exchange.place(order);

        assertThatExceptionOfType(OrderRejectedException.class)
                .isThrownBy(() -> exchange.cancel(SELLER, order.id()));
        exchange.cancel(BUYER, order.id());

        assertThat(buyer.availableCash()).isEqualTo(Money.of("1000.00"));
        assertThat(exchange.book(COMPANY).bestBid()).isEmpty();
    }

    @Test
    void rejectsPriceOutsideTheBand() {
        assertRejected(RejectReason.PRICE_OUT_OF_BAND, limit(BUYER, Side.BUY, 1, "12.01"));
    }

    @Test
    void rejectsBuyWhenCommissionDoesNotFit() {
        assertRejected(RejectReason.NOT_ENOUGH_CASH, limit(BUYER, Side.BUY, 100, "10.00"));
    }

    @Test
    void marketBuyMustAffordTheWholeWalkThroughTheBook() {
        exchange.place(limit(SELLER, Side.SELL, 50, "10.00"));
        exchange.place(limit(SELLER, Side.SELL, 50, "11.00"));

        assertRejected(RejectReason.NOT_ENOUGH_CASH, market(BUYER, Side.BUY, 100));
        exchange.place(market(BUYER, Side.BUY, 90));

        assertThat(buyer.cash()).isEqualTo(Money.of("50.60"));
        assertThat(exchange.lastPrice(COMPANY)).isEqualTo(Money.of("11.00"));
    }

    @Test
    void nobodyCanTradeWithThemselves() {
        exchange.place(limit(SELLER, Side.SELL, 1, "12.00"));
        seller.deposit(Money.of("100.00"));

        assertRejected(RejectReason.WOULD_TRADE_WITH_SELF, limit(SELLER, Side.BUY, 1, "12.00"));

        assertThat(exchange.lastPrice(COMPANY)).isEqualTo(Money.of("10.00"));
    }

    @Test
    void sharesWaitingToBeSoldStillEarnDividend() {
        ParticipantId ani = new ParticipantId(3);
        exchange.open(new Account(ani, Money.ZERO));
        exchange.account(ani).addShares(COMPANY, 10);
        exchange.place(limit(ani, Side.SELL, 4, "11.00"));

        assertThat(exchange.payDividend(COMPANY, new BigDecimal("0.80"))).containsExactlyInAnyOrder(
                new DividendPayment(ani, COMPANY, Money.of("8.00")),
                new DividendPayment(SELLER, COMPANY, Money.of("80.00")));

        assertThat(exchange.account(ani).cash()).isEqualTo(Money.of("8.00"));
        assertThat(seller.cash()).isEqualTo(Money.of("80.00"));
        assertThat(buyer.cash()).isEqualTo(Money.of("1000.00"));
    }

    @Test
    void withoutDividendNobodyIsPaid() {
        assertThat(exchange.payDividend(COMPANY, BigDecimal.ZERO)).isEmpty();
        // 100 акции по 0.00004 са под половин стотинка.
        assertThat(exchange.payDividend(COMPANY, new BigDecimal("0.00004"))).isEmpty();
    }

    private void assertRejected(RejectReason reason, Order order) {
        Money cash = buyer.cash();
        Money reserved = buyer.reservedCash();
        assertThatExceptionOfType(OrderRejectedException.class)
                .isThrownBy(() -> exchange.place(order))
                .satisfies(e -> assertThat(e.reason()).isEqualTo(reason));
        assertThat(order.status()).isEqualTo(OrderStatus.OPEN);
        assertThat(buyer.cash()).isEqualTo(cash);
        assertThat(buyer.reservedCash()).isEqualTo(reserved);
    }

    private LimitOrder limit(ParticipantId participant, Side side, long quantity, String price) {
        return new LimitOrder(new OrderId(nextOrderId++), participant, COMPANY, side, quantity, Money.of(price));
    }

    private Order market(ParticipantId participant, Side side, long quantity) {
        return new MarketOrder(new OrderId(nextOrderId++), participant, COMPANY, side, quantity);
    }
}
