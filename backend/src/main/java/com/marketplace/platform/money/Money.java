package com.marketplace.platform.money;

/**
 * Monetary amount in minor units (cents) with a fixed currency (RULE-102, A-01).
 * Exposed amounts are never negative; signed ledger movements are modelled as direction plus amount.
 */
public record Money(long amountMinor, String currency) {

    public static final String EUR = "EUR";

    public Money {
        if (!EUR.equals(currency)) {
            throw new IllegalArgumentException("Only EUR is supported in baseline 1");
        }
        if (amountMinor < 0) {
            throw new IllegalArgumentException("amountMinor must not be negative");
        }
    }

    public static Money eur(long amountMinor) {
        return new Money(amountMinor, EUR);
    }
}
