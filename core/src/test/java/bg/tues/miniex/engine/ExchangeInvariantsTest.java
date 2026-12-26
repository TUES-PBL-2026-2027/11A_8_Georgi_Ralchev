package bg.tues.miniex.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.LongStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Хиляди случайни поръчки: пари и акции не бива нито да се появяват, нито да изчезват. */
class ExchangeInvariantsTest {

    private static final CompanyId COMPANY = new CompanyId(1);
    private static final int TRADERS = 30;
    private static final int STEPS = 5_000;

    private final Commission commission = new Commission(new BigDecimal("0.0010"));
    private final Exchange exchange = new Exchange(commission, new PriceBand(new BigDecimal("0.20")));
    private final List<Account> accounts = LongStream.rangeClosed(1, TRADERS)
            .mapToObj(id -> new Account(new ParticipantId(id), Money.of("20000.00")))
            .toList();
    private final List<LimitOrder> waiting = new ArrayList<>();
    private final Map<ParticipantId, Money> recorded = new HashMap<>();
    private int tradeCount;

    @ParameterizedTest
    @ValueSource(longs = {1, 2, 3})
    void moneyAndSharesAreConserved(long seed) {
        Random random = new Random(seed);
        exchange.list(COMPANY, Money.of("5.00"));
        accounts.forEach(exchange::open);
        accounts.forEach(account -> account.addShares(COMPANY, 1_000));

        for (long id = 1; id <= STEPS; id++) {
            placeOrCancel(random, id);
            assertInvariants();
        }

        assertThat(tradeCount).isGreaterThan(500);
    }

    private void placeOrCancel(Random random, long id) {
        try {
            waiting.removeIf(order -> !order.status().isActive());
            if (random.nextInt(3) == 0 && !waiting.isEmpty()) {
                LimitOrder order = waiting.get(random.nextInt(waiting.size()));
                exchange.cancel(order.participant(), order.id());
                return;
            }
            Order order = randomOrder(random, id);
            OrderExecution execution = exchange.place(order);
            if (order instanceof LimitOrder limit) {
                waiting.add(limit);
            }
            for (CashMovement movement : execution.cashMovements()) {
                recorded.merge(movement.participant(), movement.amount(), Money::plus);
            }
            tradeCount += execution.trades().size();
        } catch (OrderRejectedException expected) {
            // Отказите са част от сценария. Инвариантите трябва да важат и след тях.
        }
    }

    private Order randomOrder(Random random, long id) {
        ParticipantId participant = accounts.get(random.nextInt(accounts.size())).owner();
        Side side = random.nextBoolean() ? Side.BUY : Side.SELL;
        long quantity = 1 + random.nextInt(50);
        if (random.nextInt(5) == 0) {
            return new MarketOrder(new OrderId(id), participant, COMPANY, side, quantity);
        }
        BigDecimal offset = BigDecimal.valueOf(random.nextInt(41) - 20, 2);
        Money price = new Money(exchange.lastPrice(COMPANY).amount().add(offset).max(new BigDecimal("0.01")));
        return new LimitOrder(new OrderId(id), participant, COMPANY, side, quantity, price);
    }

    private void assertInvariants() {
        long shares = accounts.stream().mapToLong(account -> account.shares(COMPANY)).sum();
        assertThat(shares).isEqualTo(1_000L * TRADERS);
        for (Account account : accounts) {
            Money movements = recorded.getOrDefault(account.owner(), Money.ZERO);
            assertThat(account.cash()).isEqualTo(Money.of("20000.00").plus(movements));
            assertThat(account.reservedCash()).isEqualTo(cashLockedByOrdersOf(account.owner()));
        }
    }

    private Money cashLockedByOrdersOf(ParticipantId participant) {
        return waiting.stream()
                .filter(order -> order.participant().equals(participant) && order.side() == Side.BUY)
                .filter(order -> order.status().isActive())
                .map(order -> commission.addTo(order.limitPrice().times(order.remaining())))
                .reduce(Money.ZERO, Money::plus);
    }
}
