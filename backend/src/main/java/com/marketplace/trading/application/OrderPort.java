package com.marketplace.trading.application;

import java.util.UUID;

/** Order creation is owned by the order flow (FEAT-008); the close and buy-now paths only ask for it. */
public interface OrderPort {

    /** Idempotent: a listing can produce at most one order, so a repeated call returns the same id. */
    UUID createForSale(UUID listingId, UUID buyerId, long amountMinor, String currency);
}
