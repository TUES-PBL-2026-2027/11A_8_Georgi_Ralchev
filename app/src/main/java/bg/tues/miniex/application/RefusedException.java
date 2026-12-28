package bg.tues.miniex.application;

/** Заявката е разбрана, но правилата не я позволяват. Нищо не е променено. */
public final class RefusedException extends RuntimeException {

    private final Refusal reason;

    public RefusedException(Refusal reason) {
        super("refused: " + reason);
        this.reason = reason;
    }

    public Refusal reason() {
        return reason;
    }
}
