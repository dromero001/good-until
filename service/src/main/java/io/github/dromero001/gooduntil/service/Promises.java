package io.github.dromero001.gooduntil.service;

import io.github.dromero001.gooduntil.core.Currency;
import io.github.dromero001.gooduntil.core.Money;
import io.github.dromero001.gooduntil.core.Quote;
import io.github.dromero001.gooduntil.core.RefusedException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * The quotes still standing, in Redis. Losing them costs nobody money: the customer asks for another. A customer has one at
 * a time for each pair of currencies, and asking again replaces it: whoever could collect them would keep the best.
 */
@Component
class Promises {

    /** Longer than any promise lasts, so that who comes late is told so and not "I do not know what you are talking about". */
    private static final Duration KEEP = Duration.ofMinutes(5);

    private static final RedisScript<Boolean> MAKE = RedisScript.of("""
            redis.call('SET', KEYS[1], ARGV[1], 'PX', ARGV[3])
            redis.call('SET', KEYS[2], ARGV[2], 'PX', ARGV[3])
            return true
            """, Boolean.class);

    private final StringRedisTemplate redis;

    Promises(StringRedisTemplate redis) {
        this.redis = redis;
    }

    void make(Quote quote) {
        redis.execute(MAKE, List.of("quote:" + quote.id(), current(quote)), write(quote), quote.id().toString(),
                String.valueOf(KEEP.toMillis()));
    }

    /** Empty if there never was such a quote, or it was long ago. */
    Optional<Quote> find(UUID id) {
        String found = redis.opsForValue().get("quote:" + id);
        if (found == null) {
            return Optional.empty();
        }
        Quote quote = read(id, found);
        if (!id.toString().equals(redis.opsForValue().get(current(quote)))) {
            throw new RefusedException(RefusedException.Reason.REPLACED);
        }
        return Optional.of(quote);
    }

    /** The same whichever way the exchange goes: the way back is as good as the way there to bet against the bank. */
    private static String current(Quote quote) {
        Currency one = quote.gives().currency();
        Currency other = quote.gets().currency();
        return "current:" + quote.customer() + ":" + (one.compareTo(other) < 0 ? one + "-" + other : other + "-" + one);
    }

    private static String write(Quote q) {
        return String.join(" ", q.customer().toString(), String.valueOf(q.gives().units()), q.gives().currency().name(),
                String.valueOf(q.gets().units()), q.gets().currency().name(), q.rate().toPlainString(), q.until().toString());
    }

    private static Quote read(UUID id, String text) {
        String[] part = text.split(" ");
        return new Quote(id, UUID.fromString(part[0]), new Money(Long.parseLong(part[1]), Currency.valueOf(part[2])),
                new Money(Long.parseLong(part[3]), Currency.valueOf(part[4])), new BigDecimal(part[5]), Instant.parse(part[6]));
    }
}
