package com.marketplace.selling.domain;

import com.marketplace.platform.money.Money;
import java.time.Instant;
import java.util.UUID;

public record Listing(
        UUID id,
        UUID sellerId,
        UUID categoryId,
        String title,
        String description,
        Condition condition,
        SaleMode saleMode,
        ListingStatus status,
        int version,
        Money price,
        AuctionTerms auction,
        Instant publishedAt,
        Instant archivedAt,
        String suspendedReasonCode,
        Instant createdAt,
        Instant updatedAt) {

    public boolean isOwnedBy(UUID userId) {
        return sellerId.equals(userId);
    }

    public Listing withStatus(ListingStatus next, Instant published, Instant archived, Instant now) {
        return new Listing(id, sellerId, categoryId, title, description, condition, saleMode, next, version + 1,
                price, auction, published, archived, suspendedReasonCode, createdAt, now);
    }

    public Listing withVersion(int nextVersion, Instant now) {
        return new Listing(id, sellerId, categoryId, title, description, condition, saleMode, status, nextVersion,
                price, auction, publishedAt, archivedAt, suspendedReasonCode, createdAt, now);
    }
}
