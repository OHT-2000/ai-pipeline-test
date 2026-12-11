package com.marketplace.catalog.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Raw catalog projection. Seller contact fields are present only to apply the sharing rule in code. */
public record ListingRow(UUID id, String title, String description, String condition, String saleMode,
                         String status, Long priceAmountMinor, String priceCurrency, Long auctionStartMinor,
                         Long auctionReserveMinor, Long auctionBuyNowMinor, Long auctionIncrementMinor, String auctionCurrency,
                         Instant auctionEndsAt, Instant publishedAt, String categorySlug, String categoryName,
                         UUID sellerId, String sellerDisplayName, String sellerCity, String sellerEmail,
                         String sellerPhone, boolean sellerContactSharing, String sellerStatus,
                         String primaryImageKey, int bidCount, Long currentHighMinor) {

    public BigDecimal priceOrStart() {
        Long amount = priceAmountMinor != null ? priceAmountMinor : auctionStartMinor;
        return amount == null ? null : BigDecimal.valueOf(amount);
    }
}
