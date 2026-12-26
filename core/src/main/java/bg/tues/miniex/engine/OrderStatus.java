package bg.tues.miniex.engine;

public enum OrderStatus {
    OPEN,
    PARTIALLY_FILLED,
    FILLED,
    CANCELLED;

    /** Може ли поръчката още да се изпълнява или да се отмени. */
    public boolean isActive() {
        return this == OPEN || this == PARTIALLY_FILLED;
    }
}
