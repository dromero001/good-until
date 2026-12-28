package io.github.dromero001.gooduntil.service

import static io.github.dromero001.gooduntil.core.Currency.*
import static io.github.dromero001.gooduntil.core.RefusedException.Reason.*

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import io.github.dromero001.gooduntil.core.Currency
import io.github.dromero001.gooduntil.core.Money
import io.github.dromero001.gooduntil.core.Price
import io.github.dromero001.gooduntil.core.RefusedException
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import org.jooq.DSLContext
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.dao.TransientDataAccessException
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import org.springframework.transaction.CannotCreateTransactionException
import org.springframework.transaction.support.TransactionTemplate
import org.testcontainers.containers.GenericContainer
import org.testcontainers.postgresql.PostgreSQLContainer
import spock.lang.Specification

/** The whole service, on a real PostgreSQL and a real Redis. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(World)
class ExchangesSpec extends Specification {

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer('postgres:19-alpine')
    static final GenericContainer REDIS = new GenericContainer('redis:8-alpine').withExposedPorts(6379)

    static {
        POSTGRES.start()
        REDIS.start()
    }

    static class TestClock extends Clock {
        volatile Instant now = Instant.parse('2026-12-29T10:00:00Z')
        Instant instant() { now }
        ZoneId getZone() { ZoneOffset.UTC }
        Clock withZone(ZoneId zone) { this }
        void advance(Duration time) { now = now + time }
    }

    /** A euro is always 1.10 dollars or 160 yens. */
    static class StillMarket implements Market {
        static final EURO = [(EUR): 1.0, (USD): 1.10, (GBP): 0.85, (JPY): 160.0, (KWD): 0.34]
        TestClock clock
        volatile Instant stoppedAt
        Price price(Currency sold, Currency bought) {
            new Price((EURO[bought] as BigDecimal) / (EURO[sold] as BigDecimal), stoppedAt ?: clock.instant())
        }
    }

    @TestConfiguration
    static class World {
        @Bean @Primary TestClock testClock() { new TestClock() }
        @Bean @Primary StillMarket stillMarket(TestClock clock) { new StillMarket(clock: clock) }
    }

    @DynamicPropertySource
    static void containers(DynamicPropertyRegistry registry) {
        registry.add('spring.datasource.url') { POSTGRES.jdbcUrl }
        registry.add('spring.datasource.username') { POSTGRES.username }
        registry.add('spring.datasource.password') { POSTGRES.password }
        registry.add('spring.data.redis.host') { REDIS.host }
        registry.add('spring.data.redis.port') { REDIS.firstMappedPort }
    }

    @Autowired Exchanges exchanges
    @Autowired DSLContext sql
    @Autowired TransactionTemplate transaction
    @Autowired TestClock clock
    @Autowired StillMarket market
    @LocalServerPort int port

    def "a customer changes a hundred euros into dollars"() {
        given:
        def customer = customerWith('1000.00', EUR)

        when:
        def quote = exchanges.quote(customer, Money.of('100.00', EUR), USD)
        accept(quote.id())

        then:
        wallets(customer) == [EUR: '900.00', USD: '109.67']
        theBooksBalance()
    }

    def "saying yes fifty times at once is one exchange"() {
        given:
        def customer = customerWith('1000.00', EUR)
        def quote = exchanges.quote(customer, Money.of('100.00', EUR), USD)

        when:
        together((1..50).collect { { -> insist { accept(quote.id()) } } })

        then:
        wallets(customer) == [EUR: '900.00', USD: '109.67']
        theBooksBalance()
    }

    def "whoever repeats a yes after the time is up still gets the exchange, and not an error"() {
        given:
        def quote = exchanges.quote(customerWith('1000.00', EUR), Money.of('100.00', EUR), USD)
        def first = accept(quote.id())

        when:
        clock.advance(Duration.ofMinutes(10))

        then:
        accept(quote.id()) == first
    }

    def "a yes that arrived in time is good even if we take long to deal with it"() {
        given:
        def quote = exchanges.quote(customerWith('1000.00', EUR), Money.of('100.00', EUR), USD)
        def arrived = clock.instant() + Duration.ofSeconds(30)

        when:
        clock.advance(Duration.ofSeconds(40))

        then:
        exchanges.accept(quote.id(), arrived).got() == quote.gets()
    }

    def "a yes that arrived in time and found the bank busy is still in time when it is repeated"() {
        given: 'somebody else holds the wallets'
        def customer = customerWith('1000.00', EUR)
        def quote = exchanges.quote(customer, Money.of('100.00', EUR), USD)
        def holding = holdTheWalletsOf(customer)
        clock.advance(Duration.ofSeconds(31))

        when:
        accept(quote.id())

        then: 'the bank says it is busy'
        thrown(TransientDataAccessException)

        when: 'the customer asks again, late by now'
        holding.release()
        clock.advance(Duration.ofSeconds(10))

        then:
        accept(quote.id()).got() == quote.gets()

        cleanup:
        holding?.release()
    }

    def "while a yes is being dealt with, repeating it or asking for another price does not undo it"() {
        given:
        def customer = customerWith('1000.00', EUR)
        def quote = exchanges.quote(customer, Money.of('100.00', EUR), USD)
        def holding = holdTheWalletsOf(customer)
        clock.advance(Duration.ofSeconds(31))
        def first = Executors.newVirtualThreadPerTaskExecutor().submit({ insist { accept(quote.id()) } } as Callable)
        Thread.sleep(300)

        when: 'the first yes waits for the wallets, and meanwhile the customer repeats it late and asks for another price'
        clock.advance(Duration.ofSeconds(5))
        exchanges.quote(customer, Money.of('100.00', EUR), USD)
        def second = Executors.newVirtualThreadPerTaskExecutor().submit({ insist { accept(quote.id()) } } as Callable)
        holding.release()

        then:
        first.get() == second.get()
        wallets(customer) == [EUR: '900.00', USD: '109.67']

        cleanup:
        holding?.release()
    }

    def "a yes without the money does not keep the price waiting for it"() {
        given:
        def customer = customerWith('50.00', EUR)
        def quote = exchanges.quote(customer, Money.of('100.00', EUR), USD)

        when:
        accept(quote.id())

        then:
        def poor = thrown(RefusedException)
        poor.reason() == NOT_ENOUGH_MONEY

        when: 'the money comes when the thirty seconds are over'
        clock.advance(Duration.ofSeconds(40))
        exchanges.deposit(customer, Money.of('100.00', EUR))
        accept(quote.id())

        then:
        def late = thrown(RefusedException)
        late.reason() == TOO_LATE
    }

    def "repeating a yes gives exactly the same answer"() {
        given: 'a rate that ends in zeros and a clock with nanoseconds'
        clock.now = Instant.parse('2026-12-29T10:00:00.123456789Z')
        def quote = exchanges.quote(customerWith('1000.00', EUR), Money.of('100.00', EUR), GBP)

        expect:
        accept(quote.id()) == accept(quote.id())
        post("/quotes/${quote.id()}/acceptance", [:]).body == post("/quotes/${quote.id()}/acceptance", [:]).body
    }

    def "too late, the promise is over and nothing moves"() {
        given:
        def customer = customerWith('1000.00', EUR)
        def quote = exchanges.quote(customer, Money.of('100.00', EUR), USD)
        clock.advance(Duration.ofSeconds(33))

        when:
        accept(quote.id())

        then:
        def refused = thrown(RefusedException)
        refused.reason() == TOO_LATE
        wallets(customer) == [EUR: '1000.00']
    }

    def "asking for another price gives up the one before, in either direction"() {
        given:
        def customer = customerWith('1000.00', EUR)
        def old = exchanges.quote(customer, Money.of('100.00', EUR), USD)
        def yens = exchanges.quote(customer, Money.of('100.00', EUR), JPY)
        exchanges.quote(customer, Money.of('100.00', USD), EUR)

        when: 'another pair of currencies is another matter'
        accept(yens.id())

        then:
        noExceptionThrown()

        when:
        accept(old.id())

        then:
        def refused = thrown(RefusedException)
        refused.reason() == REPLACED
    }

    def "two exchanges at once cannot spend the same euros"() {
        given:
        def customer = customerWith('100.00', EUR)
        def quotes = [USD, GBP, JPY, KWD].collect { exchanges.quote(customer, Money.of('100.00', EUR), it) }

        when:
        def answers = together(quotes.collect { quote -> { ->
            try {
                insist { accept(quote.id()) }
                'DONE'
            } catch (RefusedException e) {
                e.reason().name()
            }
        } })

        then:
        answers.countBy { it } == [DONE: 1, NOT_ENOUGH_MONEY: 3]
        theBooksBalance()
    }

    def "three hundred crossing exchanges of one customer all go through, and no money appears"() {
        given:
        def customer = customerWith('100000.00', EUR)
        [USD, GBP, JPY, KWD].each { accept(exchanges.quote(customer, Money.of('10000.00', EUR), it).id()) }
        def pairs = [Currency.values().toList(), Currency.values().toList()].combinations().findAll { a, b -> a < b }
        def random = new Random(29)

        when: 'thirty times, one exchange for each of the ten pairs, each in one direction or the other, all at once'
        def done = (1..30).collectMany {
            def quotes = pairs.collect { a, b ->
                def (from, to) = random.nextBoolean() ? [a, b] : [b, a]
                insist { exchanges.quote(customer, Money.of('10', from), to) }
            }
            together(quotes.collect { quote -> { -> insist { accept(quote.id()) } } })
        }

        then:
        done.size() == 300
        done*.id().toSet().size() == 300
        theBooksBalance()
        sql.fetchValue("select deadlocks from pg_stat_database where datname = current_database()") == 0
    }

    def "with no news from the market there are no promises"() {
        given:
        market.stoppedAt = clock.instant() - Duration.ofSeconds(6)

        when:
        exchanges.quote(customerWith('1000.00', EUR), Money.of('100.00', EUR), USD)

        then:
        def refused = thrown(RefusedException)
        refused.reason() == PRICE_TOO_OLD

        cleanup:
        market.stoppedAt = null
    }

    def "over HTTP: a price, a yes, and the wallets"() {
        given:
        def customer = customerWith('1000.00', EUR)

        when:
        def quote = post('/quotes', [customer: customer, amount: '100', sell: 'EUR', buy: 'JPY'])

        then:
        quote.status == 200
        quote.body.gets == '15952'
        quote.body.goodForMillis == 30_000

        and:
        post("/quotes/${quote.body.id}/acceptance", [:]).body.got == '15952'
        post("/quotes/${UUID.randomUUID()}/acceptance", [:]).status == 410
    }

    def "over HTTP, #amount #sell to #buy is answered with #status"() {
        expect:
        post('/quotes', [customer: UUID.randomUUID(), amount: amount, sell: sell, buy: buy]).status == status

        where:
        amount   | sell  | buy   || status
        '10.5'   | 'JPY' | 'EUR' || 400
        '10.005' | 'EUR' | 'USD' || 400
        '-1'     | 'EUR' | 'USD' || 400
        '10'     | 'XXX' | 'USD' || 400
        '10'     | 'EUR' | 'EUR' || 422
        '0'      | 'EUR' | 'USD' || 422
    }

    private accept(UUID quote) { exchanges.accept(quote, clock.instant()) }

    private UUID customerWith(String amount, Currency currency) {
        def customer = UUID.randomUUID()
        exchanges.deposit(customer, Money.of(amount, currency))
        customer
    }

    private Map wallets(UUID customer) {
        exchanges.wallets(customer).collectEntries { [(it.key.name()): it.value.amount().toPlainString()] }
    }

    private static List together(List<Closure> tasks) {
        def start = new CountDownLatch(1)
        def threads = Executors.newVirtualThreadPerTaskExecutor()
        try {
            def futures = tasks.collect { task -> threads.submit({ start.await(); task.call() } as Callable) }
            start.countDown()
            return futures.collect { it.get() }
        } finally {
            threads.close()
        }
    }

    /** Takes the locks of a customer's wallets, as another exchange would, until it is told to let go. */
    private Map holdTheWalletsOf(UUID customer) {
        def held = new CountDownLatch(1)
        def letGo = new CountDownLatch(1)
        def done = Thread.startVirtualThread {
            transaction.executeWithoutResult {
                sql.fetch('select * from wallet where customer_id = ? for update', customer)
                held.countDown()
                letGo.await()
            }
        }
        held.await()
        [release: { -> letGo.countDown(); done.join() }]
    }

    private static insist(Closure ask) {
        for (int n = 0; n < 50; n++) {
            try {
                return ask.call()
            } catch (CannotCreateTransactionException | TransientDataAccessException ignored) {
                Thread.sleep(100)
            }
        }
        throw new AssertionError('Still too busy' as Object)
    }

    private void theBooksBalance() {
        assert sql.fetch('select currency from entry group by currency having sum(amount) <> 0').isEmpty()
        assert sql.fetch('''
            select w.customer_id from wallet w
            where w.balance <> (select coalesce(sum(e.amount), 0) from entry e where e.customer_id = w.customer_id and e.currency = w.currency)''').isEmpty()
    }

    private Map post(String path, Map body) {
        def request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:$port$path")).header('Content-Type', 'application/json')
                .POST(HttpRequest.BodyPublishers.ofString(JsonOutput.toJson(body))).build()
        def response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString())
        [status: response.statusCode(), body: new JsonSlurper().parseText(response.body())]
    }
}
