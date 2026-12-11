package com.marketplace.catalog.domain;

import com.marketplace.platform.money.Money;
import java.time.Instant;
import java.util.UUID;

public record ListingCard(UUID id, String title, String primaryImageUrl, String saleMode, Money price,
                          Money currentHighBid, int bidCount, Instant endsAt, long timeRemainingSeconds,
                          boolean reserveMet, SellerSummary seller, CategorySummary category) {
}
