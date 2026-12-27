package io.github.dromero001.gooduntil.service;

import io.github.dromero001.gooduntil.core.Currency;
import io.github.dromero001.gooduntil.core.Price;

/** Where the prices come from. */
interface Market {

    Price price(Currency sold, Currency bought);
}
