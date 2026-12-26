package bg.tues.miniex.engine;

/** Борсата отказва заявката. Нищо в книгата и в сметките не е променено. */
public final class OrderRejectedException extends RuntimeException {

    private final RejectReason reason;

    public OrderRejectedException(RejectReason reason) {
        super("rejected: " + reason);
        this.reason = reason;
    }

    public RejectReason reason() {
        return reason;
    }
}
