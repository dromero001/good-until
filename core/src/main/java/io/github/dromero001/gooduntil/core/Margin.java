package io.github.dromero001.gooduntil.core;

import java.math.BigDecimal;
import java.time.Instant;

/** What the bank keeps. More while the market is closed: on opening, the price may be another one. */
public final class Margin {

    public static final BigDecimal WEEK = new BigDecimal("0.003");
    public static final BigDecimal WEEKEND = new BigDecimal("0.010");

    private Margin() {
    }

    public static BigDecimal at(Instant now) {
        return MarketHours.isClosed(now) ? WEEKEND : WEEK;
    }
}
