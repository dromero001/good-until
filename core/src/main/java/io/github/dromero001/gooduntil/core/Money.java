package io.github.dromero001.gooduntil.core;

import java.math.BigDecimal;

/** @param units how many of the currency's smallest part: cents, yens or thousandths of a dinar */
public record Money(long units, Currency currency) {

    public static Money of(String amount, Currency currency) {
        return new Money(new BigDecimal(amount).movePointRight(currency.decimals()).longValueExact(), currency);
    }

    public BigDecimal amount() {
        return BigDecimal.valueOf(units, currency.decimals());
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(units, same(other).units), currency);
    }

    public Money minus(Money other) {
        return new Money(Math.subtractExact(units, same(other).units), currency);
    }

    public Money negated() {
        return new Money(Math.negateExact(units), currency);
    }

    public boolean isMoreThan(Money other) {
        return units > same(other).units;
    }

    public boolean isPositive() {
        return units > 0;
    }

    private Money same(Money other) {
        if (currency != other.currency) {
            throw new IllegalArgumentException(currency + " and " + other.currency + " cannot be added or compared");
        }
        return other;
    }
}
