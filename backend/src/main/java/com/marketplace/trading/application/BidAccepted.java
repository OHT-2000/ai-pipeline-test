package com.marketplace.trading.application;

import com.marketplace.platform.money.Money;
import java.time.Instant;
import java.util.UUID;

public record BidAccepted(UUID id, Money amount, String status, Instant placedAt, Money currentHighBid,
                          int bidCount, Money minimumNextBid) {
}
