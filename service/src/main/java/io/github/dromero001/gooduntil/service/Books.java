package io.github.dromero001.gooduntil.service;

import static io.github.dromero001.gooduntil.service.db.Tables.ENTRY;
import static io.github.dromero001.gooduntil.service.db.Tables.EXCHANGE;
import static io.github.dromero001.gooduntil.service.db.Tables.WALLET;

import io.github.dromero001.gooduntil.core.Currency;
import io.github.dromero001.gooduntil.core.Money;
import io.github.dromero001.gooduntil.core.Quote;
import io.github.dromero001.gooduntil.service.db.tables.records.ExchangeRecord;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

@Repository
class Books {

    enum Holder { CUSTOMER, BANK, OUTSIDE }

    /** @param rate the one the customer was promised */
    record Exchange(UUID id, UUID customer, Money gave, Money got, BigDecimal rate, Instant at) {
    }

    private final DSLContext sql;
    private final Clock clock;

    Books(DSLContext sql, Clock clock) {
        this.sql = sql;
        this.clock = clock;
    }

    /**
     * Nobody else touches these wallets until the transaction ends. They are always locked in the same order: if one exchange took
     * euros first and another dollars first, each could end up waiting for the other for ever.
     */
    Map<Currency, Money> lock(UUID customer, Currency one, Currency other) {
        Map<Currency, Money> wallets = new EnumMap<>(Currency.class);
        for (Currency currency : List.of(one, other).stream().sorted().distinct().toList()) {
            sql.insertInto(WALLET).set(WALLET.CUSTOMER_ID, customer).set(WALLET.CURRENCY, currency.name()).set(WALLET.BALANCE, 0L)
                    .onConflictDoNothing().execute();
            wallets.put(currency, new Money(sql.select(WALLET.BALANCE).from(WALLET)
                    .where(WALLET.CUSTOMER_ID.eq(customer)).and(WALLET.CURRENCY.eq(currency.name()))
                    .forUpdate().fetchSingle(WALLET.BALANCE), currency));
        }
        return wallets;
    }

    void save(UUID customer, Money balance) {
        sql.update(WALLET).set(WALLET.BALANCE, balance.units())
                .where(WALLET.CUSTOMER_ID.eq(customer)).and(WALLET.CURRENCY.eq(balance.currency().name())).execute();
    }

    Map<Currency, Money> wallets(UUID customer) {
        Map<Currency, Money> all = new EnumMap<>(Currency.class);
        sql.selectFrom(WALLET).where(WALLET.CUSTOMER_ID.eq(customer)).forEach(r -> {
            Currency currency = Currency.valueOf(r.getCurrency());
            all.put(currency, new Money(r.getBalance(), currency));
        });
        return all;
    }

    Optional<Exchange> exchange(UUID id) {
        return sql.selectFrom(EXCHANGE).where(EXCHANGE.ID.eq(id)).fetchOptional(Books::read);
    }

    Exchange add(Quote quote) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.MICROS); // what PostgreSQL keeps
        ExchangeRecord r = sql.newRecord(EXCHANGE);
        r.setId(quote.id());
        r.setCustomerId(quote.customer());
        r.setGave(quote.gives().units());
        r.setGaveCurrency(quote.gives().currency().name());
        r.setGot(quote.gets().units());
        r.setGotCurrency(quote.gets().currency().name());
        r.setRate(quote.rate());
        r.setExchangedAt(now.atOffset(ZoneOffset.UTC));
        r.insert();
        return new Exchange(quote.id(), quote.customer(), quote.gives(), quote.gets(), quote.rate(), now);
    }

    void book(UUID id, UUID exchange, Holder holder, UUID customer, Money amount) {
        sql.insertInto(ENTRY).set(ENTRY.ID, id).set(ENTRY.EXCHANGE_ID, exchange).set(ENTRY.HOLDER, holder.name())
                .set(ENTRY.CUSTOMER_ID, customer).set(ENTRY.CURRENCY, amount.currency().name()).set(ENTRY.AMOUNT, amount.units())
                .set(ENTRY.BOOKED_AT, clock.instant().atOffset(ZoneOffset.UTC)).execute();
    }

    private static Exchange read(ExchangeRecord r) {
        return new Exchange(r.getId(), r.getCustomerId(), new Money(r.getGave(), Currency.valueOf(r.getGaveCurrency())),
                new Money(r.getGot(), Currency.valueOf(r.getGotCurrency())), r.getRate().stripTrailingZeros(), r.getExchangedAt().toInstant());
    }
}
