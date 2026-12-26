package bg.tues.miniex.engine;

import java.util.HashMap;
import java.util.Map;

/** Парите и акциите на един участник. Не допуска да се похарчи нещо, което е заключено или го няма. */
public final class Account {

    private final ParticipantId owner;
    private final Map<CompanyId, Holding> holdings = new HashMap<>();
    private Money cash;
    private Money reservedCash = Money.ZERO;

    public Account(ParticipantId owner, Money initialCash) {
        requireNotNegative(initialCash);
        this.owner = owner;
        this.cash = initialCash;
    }

    public ParticipantId owner() {
        return owner;
    }

    public Money cash() {
        return cash;
    }

    public Money reservedCash() {
        return reservedCash;
    }

    public Money availableCash() {
        return cash.minus(reservedCash);
    }

    public void deposit(Money amount) {
        requireNotNegative(amount);
        cash = cash.plus(amount);
    }

    public void withdraw(Money amount) {
        requireNotNegative(amount);
        requireAtMost(amount, availableCash());
        cash = cash.minus(amount);
    }

    public void reserveCash(Money amount) {
        requireNotNegative(amount);
        requireAtMost(amount, availableCash());
        reservedCash = reservedCash.plus(amount);
    }

    public void releaseCash(Money amount) {
        requireNotNegative(amount);
        requireAtMost(amount, reservedCash);
        reservedCash = reservedCash.minus(amount);
    }

    public long shares(CompanyId company) {
        return holding(company).quantity();
    }

    public long availableShares(CompanyId company) {
        return holding(company).available();
    }

    public void addShares(CompanyId company, long quantity) {
        holding(company).add(quantity);
    }

    public void removeShares(CompanyId company, long quantity) {
        holding(company).remove(quantity);
    }

    public void reserveShares(CompanyId company, long quantity) {
        holding(company).reserve(quantity);
    }

    public void releaseShares(CompanyId company, long quantity) {
        holding(company).release(quantity);
    }

    private Holding holding(CompanyId company) {
        return holdings.computeIfAbsent(company, id -> new Holding());
    }

    private static void requireNotNegative(Money amount) {
        if (amount.compareTo(Money.ZERO) < 0) {
            throw new IllegalArgumentException("amount must not be negative: " + amount);
        }
    }

    private static void requireAtMost(Money amount, Money limit) {
        if (amount.compareTo(limit) > 0) {
            throw new IllegalStateException("needs " + amount + " but has " + limit);
        }
    }
}
