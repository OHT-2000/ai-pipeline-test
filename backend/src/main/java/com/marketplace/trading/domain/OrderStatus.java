package com.marketplace.trading.domain;

/** RULE-807: an order moves forward only; the payment window and completion are the only timers. */
public enum OrderStatus {
    AWAITING_PAYMENT,
    PAID,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    public boolean payable() {
        return this == AWAITING_PAYMENT;
    }

    public boolean paidOrLater() {
        return this == PAID || this == COMPLETED;
    }
}
