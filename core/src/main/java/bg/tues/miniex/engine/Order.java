package bg.tues.miniex.engine;

import java.util.Objects;

/** Поръчка за покупка или продажба. Следи колко от нея вече е изпълнено. */
public abstract class Order {

    private final OrderId id;
    private final ParticipantId participant;
    private final CompanyId company;
    private final Side side;
    private final long quantity;
    private long filled;
    private OrderStatus status = OrderStatus.OPEN;

    protected Order(OrderId id, ParticipantId participant, CompanyId company, Side side, long quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive: " + quantity);
        }
        this.id = Objects.requireNonNull(id, "id");
        this.participant = Objects.requireNonNull(participant, "participant");
        this.company = Objects.requireNonNull(company, "company");
        this.side = Objects.requireNonNull(side, "side");
        this.quantity = quantity;
    }

    /** Приема ли тази поръчка сделка на дадената цена. */
    public abstract boolean canTradeAt(Money price);

    /** Отбелязва, че още {@code tradedQuantity} акции са изтъргувани. */
    public void fill(long tradedQuantity) {
        requireActive();
        if (tradedQuantity <= 0 || tradedQuantity > remaining()) {
            throw new IllegalArgumentException(
                    "cannot fill " + tradedQuantity + " of " + remaining() + " remaining");
        }
        filled += tradedQuantity;
        status = remaining() == 0 ? OrderStatus.FILLED : OrderStatus.PARTIALLY_FILLED;
    }

    public void cancel() {
        requireActive();
        status = OrderStatus.CANCELLED;
    }

    public long remaining() {
        return quantity - filled;
    }

    private void requireActive() {
        if (!status.isActive()) {
            throw new IllegalStateException("order " + id.value() + " is already " + status);
        }
    }

    public OrderId id() {
        return id;
    }

    public ParticipantId participant() {
        return participant;
    }

    public CompanyId company() {
        return company;
    }

    public Side side() {
        return side;
    }

    public long quantity() {
        return quantity;
    }

    public long filled() {
        return filled;
    }

    public OrderStatus status() {
        return status;
    }
}
