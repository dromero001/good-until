package io.github.dromero001.gooduntil.core

import static io.github.dromero001.gooduntil.core.Currency.*
import static io.github.dromero001.gooduntil.core.RefusedException.Reason.*

import java.math.MathContext
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import spock.lang.Specification

class QuoteSpec extends Specification {

    static final TUESDAY = Instant.parse('2026-12-29T10:00:00Z')

    def "#gives at #market becomes #gets"() {
        expect:
        offer(gives, gets.currency(), market).gets() == gets

        where: 'the bank keeps 0.3 % and what does not make a whole unit'
        gives                   | market     || gets
        Money.of('100.00', EUR) | '1.10'     || Money.of('109.67', USD)
        Money.of('100.00', EUR) | '161.5'    || Money.of('16101', JPY)
        Money.of('10000', JPY)  | '0.0019'   || Money.of('18.943', KWD)
        Money.of('1.000', KWD)  | '3.0'      || Money.of('2.99', EUR)
    }

    def "a promise lasts thirty seconds, and a yes may take two more to arrive"() {
        given:
        def quote = offer(Money.of('100.00', EUR), USD, '1.10')

        expect:
        quote.until() == TUESDAY + Duration.ofSeconds(30)

        when:
        quote.requireInTime(TUESDAY + Duration.ofSeconds(32))

        then:
        noExceptionThrown()

        when:
        quote.requireInTime(TUESDAY + Duration.ofSeconds(32) + Duration.ofNanos(1))

        then:
        def refused = thrown(RefusedException)
        refused.reason() == TOO_LATE
    }

    def "no promise is made for #why"() {
        when:
        Quote.offer(UUID.randomUUID(), UUID.randomUUID(), gives, buys, new Price(0.009, TUESDAY - age), TUESDAY)

        then:
        def refused = thrown(RefusedException)
        refused.reason() == reason

        where:
        why                       | gives                   | buys | age                   || reason
        'the same currency'       | Money.of('1.00', EUR)   | EUR  | Duration.ZERO         || SAME_CURRENCY
        'less than a cent'        | Money.of('1', JPY)      | EUR  | Duration.ZERO         || TOO_SMALL
        'nothing'                 | Money.of('0', JPY)      | EUR  | Duration.ZERO         || TOO_SMALL
        'a price six seconds old' | Money.of('10000', JPY)  | EUR  | Duration.ofSeconds(6) || PRICE_TOO_OLD
    }

    def "going there and back never makes money, not even without a margin"() {
        given:
        def random = new Random(27)
        def down = new MathContext(10, RoundingMode.DOWN)

        expect:
        100_000.times {
            def from = values()[random.nextInt(5)]
            def to = values()[random.nextInt(5)]
            def rate = new BigDecimal(Math.exp(random.nextGaussian() * 3)).round(down)
            def start = new Money(random.nextLong(1, 1_000_000), from)
            def there = Quote.convert(start, rate, to)
            def back = Quote.convert(there, BigDecimal.ONE.divide(rate, down), from)
            assert back.units() <= start.units(): "$start at $rate"
        }
    }

    def "splitting an exchange never gives more than doing it at once"() {
        given:
        def random = new Random(28)

        expect:
        100_000.times {
            def rate = new BigDecimal(random.nextDouble(0.001, 200)).round(new MathContext(10))
            def one = new Money(random.nextLong(1, 100_000), EUR)
            def two = new Money(random.nextLong(1, 100_000), EUR)
            assert Quote.convert(one, rate, USD).units() + Quote.convert(two, rate, USD).units() <= Quote.convert(one + two, rate, USD).units()
        }
    }

    def "#moment is #expected, by the clock in New York"() {
        expect:
        Margin.at(Instant.parse(moment)) == expected

        where: 'in winter New York closes at 22:00 UTC and in summer at 21:00'
        moment                 || expected
        '2026-12-25T21:59:59Z' || Margin.WEEK
        '2026-12-25T22:00:00Z' || Margin.WEEKEND
        '2026-12-26T12:00:00Z' || Margin.WEEKEND
        '2026-12-27T21:59:59Z' || Margin.WEEKEND
        '2026-12-27T22:00:00Z' || Margin.WEEK
        '2026-07-03T20:59:59Z' || Margin.WEEK
        '2026-07-03T21:00:00Z' || Margin.WEEKEND
    }

    private static Quote offer(Money gives, Currency buys, String market) {
        Quote.offer(UUID.randomUUID(), UUID.randomUUID(), gives, buys, new Price(new BigDecimal(market), TUESDAY), TUESDAY)
    }
}
