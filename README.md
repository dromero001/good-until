# Good Until

Currency exchange at a simulated bank: the customer asks for a price and for thirty seconds it is theirs, whatever the market does. [En español](LEEME.md)

> A portfolio project. Not a bank. The customers, the money and the market's prices are invented.

## The question it answers

The customer sees a price and says yes at second 29. The message arrives at second 31, and by then the market has moved. Who loses?

And its evil twin: a customer asks for a price every second, keeps them all, and only accepts the one that turned out well. They always win and the bank always
loses. How do you keep a promise without being taken for a fool?

[Our answers](docs/DECISIONS.md).

## Proof, not promises

- **Money is never made out of nothing.** 100,000 random exchanges there and back, between currencies with two, three and no decimals: nobody
  ever ends up with more than they started with. Nor by splitting one exchange into two.
- **Saying yes fifty times at once** is one exchange. So is a yes at second 29 whose answer gets lost and is repeated, tried in a real browser.
- **Knowing every price beforehand** is not enough to win: a player who sees the next hour of our market ends up with no more than they had.
- **Three hundred exchanges** by one customer, ten at a time over crossing pairs of currencies: all of them go through, none blocks another, and for every
  currency the books add up to zero. Without the order in which wallets are locked, this test fails.

## Try it

With Docker:

```
docker compose up --build --detach --wait
```

Open http://localhost:8090. You get 1,000 invented euros.

## What is here

| Module | |
|---|---|
| `core` | Margin, rounding and how long a promise lasts. No dependencies |
| `service` | HTTP and a page; promises in Redis, money in PostgreSQL through jOOQ |
| `page-tests` | The page in a real browser, with a bank that loses answers |

Java 21, Spring Boot, PostgreSQL, jOOQ, Flyway, Redis, Spock, Testcontainers, Playwright. `./gradlew check` runs the tests; it needs Java 25 and Docker. Those of the page: `npm ci && npm test` in
`page-tests`.

## Licence

[MIT](LICENSE)
