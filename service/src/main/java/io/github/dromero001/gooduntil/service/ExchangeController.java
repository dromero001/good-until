package io.github.dromero001.gooduntil.service;

import io.github.dromero001.gooduntil.core.Currency;
import io.github.dromero001.gooduntil.core.Money;
import io.github.dromero001.gooduntil.core.Quote;
import io.github.dromero001.gooduntil.core.RefusedException;
import io.github.dromero001.gooduntil.service.Books.Exchange;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Amounts travel as text, "10.50": a number in JSON may be read as one that cannot hold a cent. */
@RestController
class ExchangeController {

    record Ask(@NotNull UUID customer, @NotNull @Pattern(regexp = "\\d{1,9}(\\.\\d{1,3})?") String amount, @NotNull Currency sell,
               @NotNull Currency buy) {
    }

    record Offer(UUID id, String gives, Currency sell, String gets, Currency buy, String rate, String marginPercent, Instant until,
                 long goodForMillis) {
    }

    record Done(UUID id, String gave, Currency sold, String got, Currency bought, String rate, Instant at) {
    }

    private final Exchanges exchanges;
    private final Clock clock;

    ExchangeController(Exchanges exchanges, Clock clock) {
        this.exchanges = exchanges;
        this.clock = clock;
    }

    @PostMapping("/quotes")
    Offer quote(@Valid @RequestBody Ask ask) {
        Quote q = exchanges.quote(ask.customer(), Money.of(ask.amount(), ask.sell()), ask.buy());
        return new Offer(q.id(), text(q.gives()), q.gives().currency(), text(q.gets()), q.gets().currency(), q.rate().toPlainString(),
                q.margin().movePointRight(2).stripTrailingZeros().toPlainString(), q.until(), Quote.GOOD_FOR.toMillis());
    }

    @PostMapping("/quotes/{id}/acceptance")
    Done accept(@PathVariable UUID id) {
        Exchange e = exchanges.accept(id, clock.instant());
        return new Done(e.id(), text(e.gave()), e.gave().currency(), text(e.got()), e.got().currency(), e.rate().toPlainString(), e.at());
    }

    @GetMapping("/customers/{id}/wallets")
    Map<Currency, String> wallets(@PathVariable UUID id) {
        Map<Currency, String> all = new TreeMap<>();
        exchanges.wallets(id).forEach((currency, money) -> all.put(currency, text(money)));
        return all;
    }

    private static String text(Money money) {
        return money.amount().toPlainString();
    }

    /** An invented customer with 1,000 € to play with. */
    @RestController
    @Profile("demo")
    static class Demo {

        record Customer(UUID id) {
        }

        private final Exchanges exchanges;

        Demo(Exchanges exchanges) {
            this.exchanges = exchanges;
        }

        @PostMapping("/demo/customers")
        Customer create() {
            UUID id = UUID.randomUUID();
            exchanges.deposit(id, Money.of("1000.00", Currency.EUR));
            return new Customer(id);
        }
    }

    @RestControllerAdvice
    static class Problems {

        @ExceptionHandler
        ProblemDetail refused(RefusedException e) {
            HttpStatus status = switch (e.reason()) {
                case TOO_LATE, REPLACED -> HttpStatus.GONE;
                case PRICE_TOO_OLD -> HttpStatus.SERVICE_UNAVAILABLE;
                case SAME_CURRENCY, TOO_SMALL, NOT_ENOUGH_MONEY -> HttpStatus.UNPROCESSABLE_CONTENT;
            };
            ProblemDetail problem = ProblemDetail.forStatus(status);
            problem.setProperty("reason", e.reason().name());
            return problem;
        }

        @ExceptionHandler
        ProblemDetail notFound(NotFoundException e) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.GONE, e.getMessage());
            problem.setProperty("reason", "UNKNOWN");
            return problem;
        }

        /** More decimals than the currency has: half a cent, or a tenth of a yen. */
        @ExceptionHandler
        ProblemDetail impossibleAmount(ArithmeticException e) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "That amount does not exist in that currency");
        }

        /** PostgreSQL or Redis do not answer, or are too busy. Asking again is safe. Any other error of theirs is a bug: a 500, with its trace. */
        @ExceptionHandler({TransientDataAccessException.class, DataAccessResourceFailureException.class, RecoverableDataAccessException.class,
                RedisSystemException.class, CannotCreateTransactionException.class, TransactionSystemException.class})
        ProblemDetail tooBusy(Exception e) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, "Not now. Ask again");
        }
    }
}
