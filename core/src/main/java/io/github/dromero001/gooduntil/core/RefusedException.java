package io.github.dromero001.gooduntil.core;

/** The exchange cannot be done. Nothing has changed. */
public final class RefusedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Reason {
        SAME_CURRENCY,
        TOO_SMALL,
        PRICE_TOO_OLD,
        TOO_LATE,
        REPLACED,
        NOT_ENOUGH_MONEY
    }

    private final Reason reason;

    public RefusedException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
