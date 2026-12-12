package com.marketplace.trading.domain;

import java.util.UUID;

/** What an order needs from the listing at creation time. */
public record ListingTerms(UUID id, UUID sellerId, String title, String saleMode, String status,
                           Long priceMinor, String currency) {

    public boolean fixedPrice() {
        return "FIXED_PRICE".equals(saleMode);
    }
}
