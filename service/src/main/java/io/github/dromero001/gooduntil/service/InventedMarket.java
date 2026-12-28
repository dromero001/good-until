package io.github.dromero001.gooduntil.service;

import io.github.dromero001.gooduntil.core.Currency;
import io.github.dromero001.gooduntil.core.MarketHours;
import io.github.dromero001.gooduntil.core.Price;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Prices that move but are not real. They depend only on the time, so every copy of the service sees the same ones without having to
 * agree on anything, and they stop when the market closes. A real market would be another implementation of {@link Market}.
 *
 * <p>As anybody can work out the next price, a currency never moves more than {@link #SWING} each way: twice that is less than the
 * margin of one exchange, so knowing the future is not enough to win.
 */
@Component
class InventedMarket implements Market {

    /** What a euro is worth, more or less. */
    private static final Map<Currency, Double> EURO = Map.of(Currency.EUR, 1.0, Currency.USD, 1.15, Currency.GBP, 0.87,
            Currency.JPY, 175.0, Currency.KWD, 0.35);

    static final double FAST = 0.0004;
    static final double SLOW = 0.0010;
    static final double SWING = FAST + SLOW;

    private final Clock clock;

    InventedMarket(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Price price(Currency sold, Currency bought) {
        Instant now = MarketHours.lastOpen(clock.instant());
        double rate = euro(bought, now) / euro(sold, now);
        return new Price(new BigDecimal(rate, new MathContext(10)), now);
    }

    private static double euro(Currency currency, Instant now) {
        if (currency == Currency.EUR) {
            return 1;
        }
        double seconds = now.toEpochMilli() / 1000.0;
        double wave = Math.sin(seconds / 7 + currency.ordinal()) * FAST + Math.sin(seconds / 61 + 2 * currency.ordinal()) * SLOW;
        return EURO.get(currency) * (1 + wave);
    }
}
