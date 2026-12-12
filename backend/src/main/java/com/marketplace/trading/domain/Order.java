package com.marketplace.trading.domain;

import java.time.Instant;
import java.util.UUID;

public record Order(UUID id, UUID listingId, String listingTitle, String listingSaleMode, UUID buyerId,
                    String buyerName, UUID sellerId, String sellerName, String origin, long itemPriceMinor, long feeMinor, long totalMinor,
                    String currency, OrderStatus status, Instant paymentDueAt, Instant createdAt,
                    Instant paidAt, Instant completedAt, Instant cancelledAt, Payment payment) {

    public boolean belongsTo(UUID userId) {
        return buyerId.equals(userId) || sellerId.equals(userId);
    }

    public boolean dueAt(Instant now) {
        return status.payable() && !paymentDueAt.isAfter(now);
    }

    public boolean completableAt(Instant threshold) {
        return status == OrderStatus.PAID && paidAt != null && !paidAt.isAfter(threshold);
    }
}
