package bg.tues.miniex.engine;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Борсата на една игра: проверява поръчките, пуска ги към двигателя и урежда сметките след сделка. */
public final class Exchange {

    private final MatchingEngine engine = new MatchingEngine();
    private final Map<ParticipantId, Account> accounts = new HashMap<>();
    private final Map<OrderId, LimitOrder> waitingOrders = new HashMap<>();
    private final Map<CompanyId, Money> lastPrices = new HashMap<>();
    private final Commission commission;
    private final PriceBand priceBand;
    private boolean closed;

    public Exchange(Commission commission, PriceBand priceBand) {
        this.commission = commission;
        this.priceBand = priceBand;
    }

    public void open(Account account) {
        if (accounts.putIfAbsent(account.owner(), account) != null) {
            throw new IllegalArgumentException("participant " + account.owner().value() + " already has an account");
        }
    }

    public void list(CompanyId company, Money openingPrice) {
        if (lastPrices.putIfAbsent(company, openingPrice) != null) {
            throw new IllegalArgumentException("company " + company.value() + " is already listed");
        }
    }

    public OrderExecution place(Order order) {
        check(order);
        MatchResult result = engine.place(order);
        List<CashMovement> cashMovements = new ArrayList<>();
        result.trades().forEach(trade -> cashMovements.addAll(settle(trade, order)));
        result.restingOrder().ifPresent(this::lockFor);
        return new OrderExecution(order, result.matchedOrders(), result.trades(), cashMovements);
    }

    /** Връща в книгата поръчка, която е чакала преди рестарт. Вика се по реда на номерата. */
    public void restore(LimitOrder order) {
        book(order.company()).rest(order);
        lockFor(order);
    }

    public LimitOrder cancel(ParticipantId participant, OrderId id) {
        LimitOrder order = waitingOrders.get(id);
        if (order == null || !order.participant().equals(participant)) {
            throw new OrderRejectedException(RejectReason.UNKNOWN_ORDER);
        }
        engine.cancel(id);
        waitingOrders.remove(id);
        unlock(order, order.remaining());
        return order;
    }

    /** Чакащите поръчки на всички участници, първо най-старата. */
    public List<LimitOrder> waitingOrders() {
        return waitingOrders.values().stream()
                .sorted(Comparator.comparingLong(order -> order.id().value()))
                .toList();
    }

    /** Чакащите поръчки на участника във всички компании, първо най-старата. */
    public List<LimitOrder> waitingOrders(ParticipantId participant) {
        return waitingOrders().stream().filter(order -> order.participant().equals(participant)).toList();
    }

    /** Затваря завинаги. Преди това всяка чакаща поръчка трябва да е отменена, за да не остане нещо заключено. */
    public void close() {
        if (!waitingOrders.isEmpty()) {
            throw new IllegalStateException(waitingOrders.size() + " orders are still waiting");
        }
        closed = true;
    }

    public boolean isClosed() {
        return closed;
    }

    /**
     * Плаща дивидент на всеки, който държи акции. Заключените за продажба също се броят: докато не са продадени,
     * те са на собственика си.
     */
    public List<DividendPayment> payDividend(CompanyId company, BigDecimal perShare) {
        List<DividendPayment> payments = new ArrayList<>();
        for (Account account : accounts.values()) {
            BigDecimal exact = perShare.multiply(BigDecimal.valueOf(account.shares(company)));
            Money amount = new Money(exact.setScale(2, RoundingMode.HALF_UP));
            if (amount.isPositive()) {
                account.deposit(amount);
                payments.add(new DividendPayment(account.owner(), company, amount));
            }
        }
        return payments;
    }

    public Money lastPrice(CompanyId company) {
        requireListed(company);
        return lastPrices.get(company);
    }

    private void requireListed(CompanyId company) {
        if (!lastPrices.containsKey(company)) {
            throw new OrderRejectedException(RejectReason.UNKNOWN_COMPANY);
        }
    }

    public Account account(ParticipantId participant) {
        Account account = accounts.get(participant);
        if (account == null) {
            throw new IllegalArgumentException("no account for participant " + participant.value());
        }
        return account;
    }

    /** Влиза ли цената в коридора около последната сделка. */
    public boolean allowsPrice(CompanyId company, Money price) {
        return priceBand.allows(price, lastPrice(company));
    }

    /** Колко акции на тази цена може да плати участникът с незаключените си пари. */
    public long affordableShares(ParticipantId participant, Money price) {
        return commission.affordableShares(account(participant).availableCash(), price);
    }

    public OrderBook book(CompanyId company) {
        return engine.book(company);
    }

    // Всички проверки са преди първата промяна: отказана поръчка не оставя следи.
    private void check(Order order) {
        if (closed) {
            throw new OrderRejectedException(RejectReason.MARKET_CLOSED);
        }
        requireListed(order.company());
        if (order instanceof LimitOrder limit && !allowsPrice(limit.company(), limit.limitPrice())) {
            throw new OrderRejectedException(RejectReason.PRICE_OUT_OF_BAND);
        }
        if (book(order.company()).hasOwnOrderAgainst(order)) {
            throw new OrderRejectedException(RejectReason.WOULD_TRADE_WITH_SELF);
        }
        Account account = account(order.participant());
        if (order.side() == Side.SELL) {
            if (account.availableShares(order.company()) < order.quantity()) {
                throw new OrderRejectedException(RejectReason.NOT_ENOUGH_SHARES);
            }
        } else if (account.availableCash().compareTo(highestCost(order)) < 0) {
            throw new OrderRejectedException(RejectReason.NOT_ENOUGH_CASH);
        }
    }

    /** Най-многото, което покупката може да струва, заедно с комисионата. */
    private Money highestCost(Order order) {
        if (order instanceof LimitOrder limit) {
            return lockedCash(limit, limit.quantity());
        }
        return commission.addTo(book(order.company()).valueOfBest(Side.SELL, order.quantity()));
    }

    private Money lockedCash(LimitOrder order, long quantity) {
        return commission.addTo(order.limitPrice().times(quantity));
    }

    private List<CashMovement> settle(Trade trade, Order incoming) {
        OrderId restingId = trade.buyOrder().equals(incoming.id()) ? trade.sellOrder() : trade.buyOrder();
        LimitOrder resting = waitingOrders.get(restingId);
        unlock(resting, trade.quantity());
        if (!resting.status().isActive()) {
            waitingOrders.remove(restingId);
        }

        boolean incomingBuys = incoming.side() == Side.BUY;
        Account buyer = account(incomingBuys ? incoming.participant() : resting.participant());
        Account seller = account(incomingBuys ? resting.participant() : incoming.participant());
        seller.removeShares(trade.company(), trade.quantity());
        buyer.addShares(trade.company(), trade.quantity());
        lastPrices.put(trade.company(), trade.price());
        return transferCash(trade, buyer, seller);
    }

    private List<CashMovement> transferCash(Trade trade, Account buyer, Account seller) {
        Money value = trade.price().times(trade.quantity());
        Money fee = commission.on(value);
        buyer.withdraw(value.plus(fee));
        seller.deposit(value.minus(fee));

        List<CashMovement> movements = new ArrayList<>();
        movements.add(new CashMovement(buyer.owner(), value.negated(), LedgerReason.TRADE_BUY, trade));
        movements.add(new CashMovement(seller.owner(), value, LedgerReason.TRADE_SELL, trade));
        if (fee.isPositive()) {
            movements.add(new CashMovement(buyer.owner(), fee.negated(), LedgerReason.COMMISSION, trade));
            movements.add(new CashMovement(seller.owner(), fee.negated(), LedgerReason.COMMISSION, trade));
        }
        return movements;
    }

    private void lockFor(LimitOrder order) {
        waitingOrders.put(order.id(), order);
        Account account = account(order.participant());
        if (order.side() == Side.BUY) {
            account.reserveCash(lockedCash(order, order.remaining()));
        } else {
            account.reserveShares(order.company(), order.remaining());
        }
    }

    /**
     * Отключва това, което поръчката вече не пази, след като {@code quantity} акции от нея са изпълнени или отменени.
     * Заключеното винаги е точно колкото трябва за остатъка.
     */
    private void unlock(LimitOrder order, long quantity) {
        Account account = account(order.participant());
        if (order.side() == Side.SELL) {
            account.releaseShares(order.company(), quantity);
            return;
        }
        long stillWaiting = order.status() == OrderStatus.CANCELLED ? 0 : order.remaining();
        account.releaseCash(lockedCash(order, stillWaiting + quantity).minus(lockedCash(order, stillWaiting)));
    }
}
