package io.github.dromero001.gooduntil.core;

import io.github.dromero001.gooduntil.core.RefusedException.Reason;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * A promise: until then, you give this and you get that.
 *
 * @param rate   the customer's, with the margin already taken
 * @param margin the part of the market's price that the bank keeps: 0.003 is 0.3 %
 * @param until  the moment we tell the customer
 */
public record Quote(UUID id, UUID customer, Money gives, Money gets, BigDecimal rate, BigDecimal margin, Instant until) {

    /** What the customer is promised. */
    public static final Duration GOOD_FOR = Duration.ofSeconds(30);

    /** Extra time we give and do not announce, for a yes that left in time and was slow to arrive. */
    public static final Duration JOURNEY = Duration.ofSeconds(2);

    /** An older price is not the market's price any more, and nobody should be promised it. While it is closed, the last one is. */
    public static final Duration FRESH = Duration.ofSeconds(5);

    /** Always rounded down: enough digits for any amount, and never in favour of who gives. */
    private static final MathContext RATE = new MathContext(10, RoundingMode.DOWN);

    public static Quote offer(UUID id, UUID customer, Money gives, Currency buys, Price market, Instant now) {
        if (gives.currency() == buys) {
            throw new RefusedException(Reason.SAME_CURRENCY);
        }
        if (market.at().plus(FRESH).isBefore(MarketHours.lastOpen(now))) {
            throw new RefusedException(Reason.PRICE_TOO_OLD);
        }
        BigDecimal margin = Margin.at(now);
        BigDecimal rate = market.rate().multiply(BigDecimal.ONE.subtract(margin), RATE).stripTrailingZeros();
        Money gets = convert(gives, rate, buys);
        if (!gives.isPositive() || !gets.isPositive()) {
            throw new RefusedException(Reason.TOO_SMALL);
        }
        return new Quote(id, customer, gives, gets, rate, margin, now.plus(GOOD_FOR));
    }

    /** What does not make a whole cent stays in the bank, so splitting an exchange, or undoing it, never makes money. */
    static Money convert(Money gives, BigDecimal rate, Currency buys) {
        return new Money(gives.amount().multiply(rate).movePointRight(buys.decimals()).setScale(0, RoundingMode.DOWN).longValueExact(), buys);
    }

    /** @param arrived when the customer's yes reached us for the first time, not when we got round to it: our queue is not the customer's fault */
    public void requireInTime(Instant arrived) {
        if (arrived.isAfter(until.plus(JOURNEY))) {
            throw new RefusedException(Reason.TOO_LATE);
        }
    }
}
