package com.marketplace.catalog.domain;

import com.marketplace.platform.money.Money;
import java.time.Instant;

public record BidView(Money amount, Instant placedAt, String bidderDisplayName) {
}
