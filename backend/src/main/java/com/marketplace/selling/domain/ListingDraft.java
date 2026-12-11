package com.marketplace.selling.domain;

import com.marketplace.platform.money.Money;
import java.util.UUID;

/** The mutable content of a listing as supplied by its seller. */
public record ListingDraft(
        String title,
        String description,
        UUID categoryId,
        Condition condition,
        SaleMode saleMode,
        Money price,
        AuctionTerms auction) {
}
