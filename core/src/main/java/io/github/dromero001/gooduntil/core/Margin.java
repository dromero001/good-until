package io.github.dromero001.gooduntil.core;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * What the bank keeps. More at weekends: the market is closed from Friday to Sunday, 17:00 in New York, and on opening the price
 * may be another one.
 */
public final class Margin {

    public static final BigDecimal WEEK = new BigDecimal("0.003");
    public static final BigDecimal WEEKEND = new BigDecimal("0.010");

    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final LocalTime CLOSE = LocalTime.of(17, 0);

    private Margin() {
    }

    public static BigDecimal at(Instant now) {
        return isClosed(now) ? WEEKEND : WEEK;
    }

    static boolean isClosed(Instant now) {
        ZonedDateTime there = now.atZone(NEW_YORK);
        boolean afterClose = !there.toLocalTime().isBefore(CLOSE);
        DayOfWeek day = there.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.FRIDAY && afterClose || day == DayOfWeek.SUNDAY && !afterClose;
    }
}
