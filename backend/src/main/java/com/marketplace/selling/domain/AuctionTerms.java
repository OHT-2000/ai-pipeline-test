package com.marketplace.selling.domain;

import com.marketplace.platform.money.Money;
import java.time.Instant;

public record AuctionTerms(Money startPrice, Money reservePrice, Money buyNowPrice, Money minimumIncrement,
                           Instant endsAt) {
}
