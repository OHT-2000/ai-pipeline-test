package com.marketplace.trading.application;

import java.util.UUID;

/** ADR-007: the simulated provider always captures; a real one would return a pending state. */
public interface PaymentGateway {

    String capture(UUID orderId, long amountMinor, String currency);
}
