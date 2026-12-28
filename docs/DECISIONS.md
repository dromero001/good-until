# Good Until — decisions

[En español](es/DECISIONS.md)

## 1. A yes counts from when it arrives, and it may take two seconds more

We tell the customer thirty seconds and accept the yes for thirty-two. Those two extra seconds are for the journey: whoever pressed at second 29 kept
their side. They are not announced, or people would count on them.

What is timed is **when the yes reaches us for the first time**, not when we deal with it. That moment is written down in Redis, next to the promise, before touching the
database. If the database is busy and the customer has to say yes again, the first one counts. And a yes repeated while the first is still being dealt with waits for it and gets the
same exchange, instead of "too late".

If Redis does not answer either, the yes has not been written down and the thirty seconds go on running. And a yes from somebody without the money does not keep the price waiting: otherwise it would be
a way of having five minutes instead of thirty seconds.

The page counts down with the device's stopwatch and not its clock, which may be minutes wrong.

## 2. One promise at a time

A guaranteed price is a free bet against the bank: if the market moves in your favour you accept, and if not you let it go. With one promise that is worth
little, and the margin pays for it. Whoever could collect sixty would keep the best one.

So **asking for a new price gives up the one before**, for the same two currencies in either direction. Unless the customer had already said yes to it.

## 3. What does not make a whole cent stays in the bank

Amounts are rounded down, always. The customer loses less than one cent, yen or thousandth of a dinar, and in exchange no combination of exchanges makes money
appear. Rounding to the nearest looks fairer until somebody exchanges one yen ten thousand times.

The rate the customer sees is rounded down too, before it is used, and the page shows all its digits: the sum can be done again by hand.

## 4. Promises in Redis, money in PostgreSQL

A promise lives for seconds and losing it costs nobody money: the customer asks for another one. An exchange is for ever.

The exchange has the promise's own id as primary key, so **a promise can only be used once** even if Redis forgets it was used. Accepting again returns the exchange
already made.

## 5. Wallets are always locked in the same order

An exchange touches two wallets. If one locked euros and waited for yens while another locked yens and waited for euros, they would wait for ever. They are always
locked in the order of the list of currencies, whichever way the exchange goes.

The bank's own position is not in a row, because every exchange by every customer would queue for it. It is the sum of its entries.

## 6. More margin at weekends

The market closes from Friday to Sunday, at 17:00 in New York. The price we have is Friday's, and Monday's may be another. The margin goes from 0.3 % to 1 %, and the page says which one it is. It
follows New York's clock, which does not change to summer time on the same day as Europe's.

While the market is open, a price more than five seconds old is not offered. While it is closed, the last one is.

## Known limits

- **Nobody identifies themselves**: whoever knows a customer's id can exchange their money.
- The market is invented and anybody can work out its next price. So that nobody wins by knowing it, a currency moves less than the margin of one exchange. A real market gives no such guarantee.
- The bank does not buy anywhere what it sells, so it takes all the risk of the price moving.
- Several copies of the service need clocks that agree: two seconds of difference would eat the time for the journey.
- Nothing limits how many prices a customer asks for, only how many they can keep.
