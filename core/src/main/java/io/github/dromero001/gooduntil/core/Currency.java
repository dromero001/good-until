package io.github.dromero001.gooduntil.core;

/** Not all money has cents: a yen has no smaller part and a Kuwaiti dinar has a thousand. */
public enum Currency {
    EUR(2), USD(2), GBP(2), JPY(0), KWD(3);

    private final int decimals;

    Currency(int decimals) {
        this.decimals = decimals;
    }

    public int decimals() {
        return decimals;
    }
}
