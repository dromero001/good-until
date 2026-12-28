package io.github.dromero001.gooduntil.service

import io.github.dromero001.gooduntil.core.Currency
import io.github.dromero001.gooduntil.core.Margin
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import spock.lang.Specification

class InventedMarketSpec extends Specification {

    static final TUESDAY = Instant.parse('2026-12-29T10:00:00Z')

    def "whoever knows every price beforehand does not win either"() {
        given: 'the best somebody can have in each currency, second by second for an hour, starting with a thousand euros'
        double keep = 1 - Margin.WEEK.doubleValue()
        def best = [(Currency.EUR): 1000d]

        when:
        for (int second = 0; second < 3600; second++) {
            def rates = prices(TUESDAY.plusSeconds(second))
            def next = new EnumMap(Currency)
            Currency.values().each { to ->
                next[to] = best.collect { from, amount -> from == to ? amount : amount * rates[from][to] * keep }.max()
            }
            best = next
        }

        then:
        best[Currency.EUR] <= 1000d
    }

    def "prices move while the market is open and stop when it closes"() {
        expect:
        price(TUESDAY) != price(TUESDAY + Duration.ofSeconds(5))
        price(Instant.parse('2026-12-26T12:00:00Z')) == price(Instant.parse('2026-12-27T12:00:00Z'))
        price(Instant.parse('2026-12-26T12:00:00Z')).at() == Instant.parse('2026-12-25T22:00:00Z')
    }

    private static price(Instant now) { new InventedMarket(Clock.fixed(now, ZoneOffset.UTC)).price(Currency.EUR, Currency.USD) }

    private static Map prices(Instant now) {
        def market = new InventedMarket(Clock.fixed(now, ZoneOffset.UTC))
        Currency.values().collectEntries { from ->
            [(from): Currency.values().collectEntries { to -> [(to): from == to ? 1d : market.price(from, to).rate().doubleValue()] }]
        }
    }
}
