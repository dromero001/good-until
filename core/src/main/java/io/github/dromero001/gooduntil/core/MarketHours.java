package io.github.dromero001.gooduntil.core;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

/** The market closes from Friday to Sunday, 17:00 in New York. */
public final class MarketHours {

    private static final ZoneId NEW_YORK = ZoneId.of("America/New_York");
    private static final LocalTime CLOSE = LocalTime.of(17, 0);

    private MarketHours() {
    }

    public static boolean isClosed(Instant now) {
        ZonedDateTime there = now.atZone(NEW_YORK);
        boolean afterClose = !there.toLocalTime().isBefore(CLOSE);
        DayOfWeek day = there.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.FRIDAY && afterClose || day == DayOfWeek.SUNDAY && !afterClose;
    }

    /** Now, or the moment it closed if it is closed: there is no newer price than the one of that moment. */
    public static Instant lastOpen(Instant now) {
        return isClosed(now)
                ? now.atZone(NEW_YORK).with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY)).with(CLOSE).toInstant()
                : now;
    }
}
