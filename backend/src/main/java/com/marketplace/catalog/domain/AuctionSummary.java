package com.marketplace.catalog.domain;

import com.marketplace.platform.money.Money;
import java.time.Instant;

/** RULE-605: the reserve amount never leaves the server; only the met flag does. */
public record AuctionSummary(Money currentHighBid, int bidCount, Instant endsAt, long timeRemainingSeconds,
                             boolean reserveMet) {
}
