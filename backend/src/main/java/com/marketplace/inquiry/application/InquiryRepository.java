package com.marketplace.inquiry.application;

import com.marketplace.inquiry.domain.InquiryThread;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InquiryRepository {

    record ThreadTarget(UUID listingId, UUID sellerId, String title, String status) {
    }

    Optional<ThreadTarget> lockListing(UUID listingId);

    Optional<UUID> findThreadId(UUID listingId, UUID buyerId);

    UUID insertThread(UUID listingId, UUID buyerId, UUID sellerId);

    Optional<InquiryThread> findById(UUID threadId);

    UUID insertMessage(UUID threadId, UUID senderId, String body);

    void closeThread(UUID threadId, Instant closedAt);

    List<InquiryThread> listFor(UUID userId, boolean asSeller, int offset, int limit);

    long countFor(UUID userId, boolean asSeller);
}
