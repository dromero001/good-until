package io.github.dromero001.gooduntil.core;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * What the market says.
 *
 * @param rate how many of the currency bought for one of the currency sold
 * @param at   when it said it
 */
public record Price(BigDecimal rate, Instant at) {
}
