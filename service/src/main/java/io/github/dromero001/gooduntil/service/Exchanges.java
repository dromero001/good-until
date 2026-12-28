package io.github.dromero001.gooduntil.service;

import io.github.dromero001.gooduntil.core.Currency;
import io.github.dromero001.gooduntil.core.Money;
import io.github.dromero001.gooduntil.core.Quote;
import io.github.dromero001.gooduntil.core.RefusedException;
import io.github.dromero001.gooduntil.core.RefusedException.Reason;
import io.github.dromero001.gooduntil.service.Books.Exchange;
import io.github.dromero001.gooduntil.service.Books.Holder;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class Exchanges {

    private final Market market;
    private final Promises promises;
    private final Books books;
    private final TransactionTemplate transaction;
    private final Clock clock;

    Exchanges(Market market, Promises promises, Books books, TransactionTemplate transaction, Clock clock) {
        this.market = market;
        this.promises = promises;
        this.books = books;
        this.transaction = transaction;
        this.clock = clock;
    }

    Quote quote(UUID customer, Money gives, Currency buys) {
        Quote quote = Quote.offer(UUID.randomUUID(), customer, gives, buys, market.price(gives.currency(), buys), clock.instant());
        promises.make(quote);
        return quote;
    }

    /**
     * Saying yes twice is saying it once: the second time gets the same exchange, even if by then the promise has ended or the first yes
     * is still being dealt with. What counts is when the first one arrived.
     *
     * @param arrived when this yes reached us
     */
    Exchange accept(UUID quoteId, Instant arrived) {
        Optional<Exchange> done = books.exchange(quoteId);
        if (done.isPresent()) {
            return done.get();
        }
        Quote quote = promises.find(quoteId).orElseThrow(() -> new NotFoundException(quoteId));
        quote.requireInTime(promises.firstYes(quote, arrived));
        try {
            return exchange(quote);
        } catch (RefusedException e) {
            promises.forgetYes(quote);
            throw e;
        }
    }

    private Exchange exchange(Quote quote) {
        return transaction.execute(t -> {
            Currency gives = quote.gives().currency();
            Currency gets = quote.gets().currency();
            Map<Currency, Money> wallets = books.lock(quote.customer(), gives, gets);
            // somebody may have finished this very exchange while we waited for the wallets
            return books.exchange(quote.id()).orElseGet(() -> {
                if (quote.gives().isMoreThan(wallets.get(gives))) {
                    throw new RefusedException(Reason.NOT_ENOUGH_MONEY);
                }
                Exchange exchange = books.add(quote);
                move(quote.id(), quote.customer(), quote.gives().negated());
                move(quote.id(), quote.customer(), quote.gets());
                books.save(quote.customer(), wallets.get(gives).minus(quote.gives()));
                books.save(quote.customer(), wallets.get(gets).plus(quote.gets()));
                return exchange;
            });
        });
    }

    /**
     * What the customer gains the bank loses, and the other way round. The bank's position is not kept in a row: every exchange in the
     * world would queue for it. It is the sum of its entries.
     */
    private void move(UUID exchange, UUID customer, Money amount) {
        books.book(UUID.randomUUID(), exchange, Holder.CUSTOMER, customer, amount);
        books.book(UUID.randomUUID(), exchange, Holder.BANK, null, amount.negated());
    }

    void deposit(UUID customer, Money amount) {
        transaction.executeWithoutResult(t -> {
            Money before = books.lock(customer, amount.currency(), amount.currency()).get(amount.currency());
            books.book(UUID.randomUUID(), null, Holder.CUSTOMER, customer, amount);
            books.book(UUID.randomUUID(), null, Holder.OUTSIDE, null, amount.negated());
            books.save(customer, before.plus(amount));
        });
    }

    Map<Currency, Money> wallets(UUID customer) {
        return books.wallets(customer);
    }
}
