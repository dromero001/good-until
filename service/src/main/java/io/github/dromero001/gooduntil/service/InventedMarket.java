package io.github.dromero001.gooduntil.service;

import io.github.dromero001.gooduntil.core.Currency;
import io.github.dromero001.gooduntil.core.Price;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Prices that move but are not real. They depend only on the time, so every copy of the service sees the same ones without having to
 * agree on anything. A real market would be another implementation of {@link Market}.
 */
@Component
class InventedMarket implements Market {

    /** What a euro is worth, more or less. */
    private static final Map<Currency, Double> EURO = Map.of(Currency.EUR, 1.0, Currency.USD, 1.15, Currency.GBP, 0.87,
            Currency.JPY, 175.0, Currency.KWD, 0.35);

    private final Clock clock;

    InventedMarket(Clock clock) {
        this.clock = clock;
    }

    @Override
    public Price price(Currency sold, Currency bought) {
        Instant now = clock.instant();
        double rate = euro(bought, now) / euro(sold, now);
        return new Price(new BigDecimal(rate, new MathContext(10)), now);
    }

    private static double euro(Currency currency, Instant now) {
        if (currency == Currency.EUR) {
            return 1;
        }
        double seconds = now.toEpochMilli() / 1000.0;
        double wave = Math.sin(seconds / 7 + currency.ordinal()) * 0.001 + Math.sin(seconds / 61 + 2 * currency.ordinal()) * 0.003;
        return EURO.get(currency) * (1 + wave);
    }
}
