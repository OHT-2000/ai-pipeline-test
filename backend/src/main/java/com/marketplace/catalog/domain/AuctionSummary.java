package com.marketplace.catalog.domain;

import com.marketplace.platform.money.Money;
import java.time.Instant;

/**
 * RULE-605: the reserve amount never leaves the server; only the met flag does. The buy-now price and
 * the next acceptable bid are included so the detail page can render the actions without guessing.
 */
public record AuctionSummary(Money currentHighBid, int bidCount, Instant endsAt, long timeRemainingSeconds,
                             boolean reserveMet, Money buyNowPrice, Money minimumNextBid) {
}
