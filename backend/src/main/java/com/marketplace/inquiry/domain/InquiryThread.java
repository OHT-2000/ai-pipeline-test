package com.marketplace.inquiry.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** AC-105: participants are named, never addressed; no email or phone lives on this aggregate. */
public record InquiryThread(UUID id, UUID listingId, String listingTitle, UUID buyerId, String buyerName,
                            String buyerCity, UUID sellerId, String sellerName, String sellerCity,
                            ThreadStatus status, Instant createdAt, Instant updatedAt, Instant closedAt,
                            List<InquiryMessage> messages) {

    public boolean involves(UUID userId) {
        return buyerId.equals(userId) || sellerId.equals(userId);
    }

    public boolean sellerIs(UUID userId) {
        return sellerId.equals(userId);
    }
}
