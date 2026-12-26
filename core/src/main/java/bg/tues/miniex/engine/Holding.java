package bg.tues.miniex.engine;

/** Акциите на един участник от една компания: колко има и колко от тях са заключени за продажба. */
final class Holding {

    private long quantity;
    private long reserved;

    long quantity() {
        return quantity;
    }

    long available() {
        return quantity - reserved;
    }

    void add(long amount) {
        requirePositive(amount);
        quantity += amount;
    }

    void remove(long amount) {
        requirePositive(amount);
        requireAtMost(amount, available());
        quantity -= amount;
    }

    void reserve(long amount) {
        requirePositive(amount);
        requireAtMost(amount, available());
        reserved += amount;
    }

    void release(long amount) {
        requirePositive(amount);
        requireAtMost(amount, reserved);
        reserved -= amount;
    }

    private static void requirePositive(long amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("share count must be positive: " + amount);
        }
    }

    private static void requireAtMost(long amount, long limit) {
        if (amount > limit) {
            throw new IllegalStateException("needs " + amount + " shares but has " + limit);
        }
    }
}
